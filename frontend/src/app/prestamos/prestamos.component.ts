import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  Subject,
  debounceTime,
  distinctUntilChanged,
  switchMap,
  takeUntil,
} from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import { ComprasService } from '../compras/compras.service';
import { SkuBusqueda } from '../compras/compras.model';
import {
  Prestamo,
  Tercero,
  TipoCierre,
  nombreDeCierre,
  nombreDeDestino,
} from './prestamos.model';
import { PrestamosService } from './prestamos.service';

/**
 * US-17 y US-18: los préstamos pendientes, registrar uno nuevo y cerrarlos.
 */
@Component({
  selector: 'app-prestamos',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './prestamos.component.html',
  styleUrl: './prestamos.component.scss',
})
export class PrestamosComponent implements OnInit, OnDestroy {
  private readonly prestamos = inject(PrestamosService);
  private readonly compras = inject(ComprasService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly destruido = new Subject<void>();

  readonly esOperador = this.auth.esOperador;
  readonly nombreDeCierre = nombreDeCierre;
  readonly nombreDeDestino = nombreDeDestino;

  readonly lista = signal<Prestamo[]>([]);
  readonly terceros = signal<Tercero[]>([]);
  readonly cargando = signal(true);
  readonly guardando = signal(false);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);

  /** Solo pendientes, o todos incluyendo los cerrados. */
  readonly soloPendientes = signal(true);

  readonly registrando = signal(false);
  readonly terceroNuevo = signal(false);

  readonly formulario = this.fb.nonNullable.group({
    terceroId: [''],
    nombre: [''],
    documentoIdentidad: [''],
    telefono: [''],
    skuId: ['', Validators.required],
    sku: [''],
    cantidad: [1, [Validators.required, Validators.min(1)]],
  });

  readonly busqueda = this.fb.nonNullable.control('');
  readonly resultados = signal<SkuBusqueda[]>([]);

  /** Qué préstamo se está cerrando. */
  readonly cerrando = signal<string | null>(null);
  readonly cierre = this.fb.nonNullable.group({
    tipoCierre: ['DEVOLUCION_MISMO' as TipoCierre, Validators.required],
    cantidad: [1, [Validators.required, Validators.min(1)]],
    destino: ['VENDIBLE'],
    skuRecibidoId: [''],
    skuRecibido: [''],
    costoRecibido: [null as number | null],
    montoPagado: [null as number | null],
  });

  readonly busquedaRecibido = this.fb.nonNullable.control('');
  readonly resultadosRecibido = signal<SkuBusqueda[]>([]);

  ngOnInit(): void {
    this.cargar();
    this.prestamos.listarTerceros().subscribe({
      next: (terceros) => this.terceros.set(terceros),
      error: () => this.error.set('No se pudo cargar la lista de terceros.'),
    });

    this.busqueda.valueChanges
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        switchMap((t) => this.compras.buscarSkus(t)),
        takeUntil(this.destruido),
      )
      .subscribe({
        next: (s) => this.resultados.set(s),
        error: () => this.resultados.set([]),
      });

    this.busquedaRecibido.valueChanges
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        switchMap((t) => this.compras.buscarSkus(t)),
        takeUntil(this.destruido),
      )
      .subscribe({
        next: (s) => this.resultadosRecibido.set(s),
        error: () => this.resultadosRecibido.set([]),
      });
  }

  ngOnDestroy(): void {
    this.destruido.next();
    this.destruido.complete();
  }

  cargar(): void {
    this.cargando.set(true);
    this.prestamos.listar(this.soloPendientes()).subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudieron cargar los préstamos.');
        this.cargando.set(false);
      },
    });
  }

  alternarCerrados(): void {
    this.soloPendientes.set(!this.soloPendientes());
    this.cargar();
  }

  // --- US-17: registrar ---

  abrirRegistro(): void {
    this.registrando.set(!this.registrando());
    this.cerrando.set(null);
    this.limpiar();
    this.formulario.reset({
      terceroId: '',
      nombre: '',
      documentoIdentidad: '',
      telefono: '',
      skuId: '',
      sku: '',
      cantidad: 1,
    });
    this.terceroNuevo.set(false);
    this.resultados.set([]);
    this.busqueda.setValue('', { emitEvent: false });
  }

  alternarTerceroNuevo(): void {
    this.terceroNuevo.set(!this.terceroNuevo());
    this.formulario.patchValue({
      terceroId: '',
      nombre: '',
      documentoIdentidad: '',
      telefono: '',
    });
  }

  elegirSku(sku: SkuBusqueda): void {
    this.formulario.patchValue({ skuId: sku.id, sku: sku.sku });
    this.resultados.set([]);
    // Sin esto el buscador conserva lo tecleado mientras arriba se muestra el
    // SKU elegido: dos valores distintos a la vista al mismo tiempo.
    this.busqueda.setValue('', { emitEvent: false });
  }

  registrar(): void {
    if (this.guardando()) {
      return;
    }
    const datos = this.formulario.getRawValue();

    // US-17 exige un tercero: uno de la lista o uno nuevo, nunca ninguno.
    if (!this.terceroNuevo() && !datos.terceroId) {
      this.error.set('Elige a quién se le presta, o crea un tercero nuevo.');
      return;
    }
    if (this.terceroNuevo() && !datos.nombre.trim()) {
      this.error.set('Escribe el nombre del tercero.');
      return;
    }
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      this.error.set('Elige el SKU y una cantidad de al menos 1.');
      return;
    }

    this.guardando.set(true);
    this.limpiar();

    this.prestamos
      .registrar({
        terceroId: this.terceroNuevo() ? null : datos.terceroId,
        terceroNuevo: this.terceroNuevo()
          ? {
              nombre: datos.nombre.trim(),
              documentoIdentidad: datos.documentoIdentidad.trim() || null,
              telefono: datos.telefono.trim() || null,
            }
          : null,
        skuId: datos.skuId,
        cantidad: datos.cantidad,
      })
      .subscribe({
        next: (resultado) => {
          this.guardando.set(false);
          this.registrando.set(false);
          this.aviso.set(
            `Prestado: ${resultado.prestamo.cantidad} de ${resultado.prestamo.sku} a ${resultado.prestamo.tercero}.`,
          );
          this.cargar();
          this.prestamos
            .listarTerceros()
            .subscribe((t) => this.terceros.set(t));
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  // --- US-18: cerrar ---

  abrirCierre(prestamo: Prestamo): void {
    this.cerrando.set(this.cerrando() === prestamo.id ? null : prestamo.id);
    this.registrando.set(false);
    this.limpiar();
    this.cierre.reset({
      tipoCierre: 'DEVOLUCION_MISMO',
      cantidad: prestamo.pendiente,
      destino: 'VENDIBLE',
      skuRecibidoId: '',
      skuRecibido: '',
      costoRecibido: null,
      montoPagado: null,
    });
    this.resultadosRecibido.set([]);
    this.busquedaRecibido.setValue('', { emitEvent: false });
  }

  elegirRecibido(sku: SkuBusqueda): void {
    this.cierre.patchValue({ skuRecibidoId: sku.id, skuRecibido: sku.sku });
    this.resultadosRecibido.set([]);
    this.busquedaRecibido.setValue('', { emitEvent: false });
  }

  cerrar(prestamo: Prestamo): void {
    if (this.guardando()) {
      return;
    }
    const datos = this.cierre.getRawValue();

    if (datos.cantidad < 1 || datos.cantidad > prestamo.pendiente) {
      this.error.set(
        `Solo quedan ${prestamo.pendiente} unidad(es) pendientes.`,
      );
      return;
    }
    if (
      datos.tipoCierre === 'ENTREGA_OTRO' &&
      (!datos.skuRecibidoId || datos.costoRecibido === null)
    ) {
      this.error.set('Elige el SKU recibido y escribe su costo.');
      return;
    }
    if (datos.tipoCierre === 'PAGO_EFECTIVO' && datos.montoPagado === null) {
      this.error.set('Escribe el monto cobrado.');
      return;
    }

    this.guardando.set(true);
    this.limpiar();

    this.prestamos
      .cerrar(prestamo.id, {
        tipoCierre: datos.tipoCierre,
        cantidad: datos.cantidad,
        destino:
          datos.tipoCierre === 'DEVOLUCION_MISMO'
            ? (datos.destino as 'VENDIBLE' | 'MERMA')
            : null,
        skuRecibidoId:
          datos.tipoCierre === 'ENTREGA_OTRO' ? datos.skuRecibidoId : null,
        costoRecibido:
          datos.tipoCierre === 'ENTREGA_OTRO' ? datos.costoRecibido : null,
        montoPagado:
          datos.tipoCierre === 'PAGO_EFECTIVO' ? datos.montoPagado : null,
      })
      .subscribe({
        next: (resultado) => {
          this.guardando.set(false);
          this.cerrando.set(null);
          this.aviso.set(
            resultado.prestamo.pendiente === 0
              ? 'Préstamo cerrado.'
              : `Cierre parcial registrado. Quedan ${resultado.prestamo.pendiente} pendientes.`,
          );
          this.cargar();
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  private limpiar(): void {
    this.error.set(null);
    this.aviso.set(null);
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.guardando.set(false);
    const cuerpo = fallo.error as ErrorApi | null;
    if (cuerpo?.campos?.length) {
      this.error.set(cuerpo.campos.map((c) => c.mensaje).join(' '));
      return;
    }
    this.error.set(
      cuerpo?.mensaje ??
        (fallo.status === 403
          ? 'Solo un operador puede registrar y cerrar préstamos.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }
}
