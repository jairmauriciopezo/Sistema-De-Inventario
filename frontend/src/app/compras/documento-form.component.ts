import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  OnDestroy,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  Subject,
  debounceTime,
  distinctUntilChanged,
  switchMap,
  takeUntil,
} from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import {
  CambioDePublicacion,
  Documento,
  GuardarLinea,
  Proveedor,
  SkuBusqueda,
  nombreDeEstado,
  nombreDeTipo,
} from './compras.model';
import { ComprasService } from './compras.service';

/** US-11: registrar o editar el documento de ingreso, siempre en borrador. */
@Component({
  selector: 'app-documento-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe],
  templateUrl: './documento-form.component.html',
  styleUrl: './documento-form.component.scss',
})
export class DocumentoFormComponent implements OnInit, OnDestroy {
  private readonly compras = inject(ComprasService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  private readonly destruido = new Subject<void>();

  readonly esOperador = this.auth.esOperador;
  readonly proveedores = signal<Proveedor[]>([]);
  readonly existente = signal<Documento | null>(null);
  readonly editando = computed(() => this.existente() !== null);
  readonly esBorrador = computed(
    () => (this.existente()?.estado ?? 'BORRADOR') === 'BORRADOR',
  );

  readonly guardando = signal(false);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);

  readonly nombreDeEstado = nombreDeEstado;
  readonly nombreDeTipo = nombreDeTipo;

  /** US-12: lo que habría que enviarle a los canales tras el último cambio. */
  readonly publicacion = signal<CambioDePublicacion[]>([]);
  readonly confirmando = signal(false);
  readonly anulando = signal(false);
  readonly motivoAnulacion = this.fb.nonNullable.control('');

  readonly formulario = this.fb.nonNullable.group({
    proveedorId: ['', Validators.required],
    tipoDocumento: ['GUIA', Validators.required],
    numero: ['', Validators.required],
    fechaEmision: ['', Validators.required],
  });

  readonly lineas = this.fb.array<
    ReturnType<DocumentoFormComponent['nuevaLinea']>
  >([]);

  /** Buscador de SKU de la línea que se está editando. */
  readonly buscandoEn = signal<number | null>(null);
  readonly busqueda = this.fb.nonNullable.control('');
  readonly resultados = signal<SkuBusqueda[]>([]);

  private nuevaLinea() {
    return this.fb.nonNullable.group({
      skuId: [''],
      sku: [''],
      producto: [''],
      // US-13: el código con el que el proveedor llama a este SKU. Escribirlo
      // en una línea sin SKU es lo que dispara la resolución automática.
      codigoProveedor: [''],
      cantidad: [1, [Validators.required, Validators.min(1)]],
      costoUnitario: [0, [Validators.required, Validators.min(0)]],
    });
  }

  ngOnInit(): void {
    this.compras.listarProveedores().subscribe({
      next: (lista) => this.proveedores.set(lista.filter((p) => p.activo)),
      error: () => this.error.set('No se pudieron cargar los proveedores.'),
    });

    this.busqueda.valueChanges
      .pipe(
        debounceTime(200),
        distinctUntilChanged(),
        switchMap((texto) => this.compras.buscarSkus(texto)),
        takeUntil(this.destruido),
      )
      .subscribe({
        next: (skus) => this.resultados.set(skus),
        error: () => this.resultados.set([]),
      });

    this.ruta.paramMap.subscribe((parametros) => {
      const id = parametros.get('id');
      if (!id) {
        this.existente.set(null);
        this.lineas.clear();
        this.agregarLinea();
        this.formulario.reset({
          proveedorId: '',
          tipoDocumento: 'GUIA',
          numero: '',
          fechaEmision: new Date().toISOString().slice(0, 10),
        });
        return;
      }

      this.compras.verDocumento(id).subscribe({
        next: (documento) => this.cargar(documento),
        error: () => this.error.set('No se pudo cargar el documento.'),
      });
    });
  }

  private cargar(documento: Documento): void {
    this.existente.set(documento);
    this.formulario.reset({
      proveedorId: documento.proveedorId,
      tipoDocumento: documento.tipoDocumento,
      numero: documento.numero,
      fechaEmision: documento.fechaEmision,
    });

    this.publicacion.set([]);
    this.lineas.clear();
    for (const linea of documento.lineas) {
      const grupo = this.nuevaLinea();
      grupo.setValue({
        skuId: linea.skuId ?? '',
        sku: linea.sku ?? '',
        producto: linea.producto ?? '',
        codigoProveedor: linea.codigoProveedor ?? '',
        cantidad: linea.cantidad,
        costoUnitario: linea.costoUnitario,
      });
      this.lineas.push(grupo);
    }
    if (this.lineas.length === 0) {
      this.agregarLinea();
    }

    // US-12: un documento confirmado no se edita.
    if (documento.estado !== 'BORRADOR') {
      this.formulario.disable();
      this.lineas.disable();
    }
  }

  agregarLinea(): void {
    this.lineas.push(this.nuevaLinea());
  }

  quitarLinea(indice: number): void {
    this.lineas.removeAt(indice);
    if (this.lineas.length === 0) {
      this.agregarLinea();
    }
    this.buscandoEn.set(null);
  }

  abrirBuscador(indice: number): void {
    this.buscandoEn.set(this.buscandoEn() === indice ? null : indice);
    this.busqueda.setValue('');
    this.resultados.set([]);
    if (this.buscandoEn() !== null) {
      this.compras
        .buscarSkus('')
        .subscribe((skus) => this.resultados.set(skus));
    }
  }

  elegirSku(indice: number, sku: SkuBusqueda): void {
    this.lineas.at(indice).patchValue({
      skuId: sku.id,
      sku: sku.sku,
      producto: sku.variante
        ? `${sku.producto} · ${sku.variante}`
        : sku.producto,
    });
    this.buscandoEn.set(null);
  }

  quitarSku(indice: number): void {
    // US-11: una línea puede quedar sin SKU en borrador; US-12 no dejará
    // confirmar así.
    this.lineas.at(indice).patchValue({ skuId: '', sku: '', producto: '' });
  }

  subtotal(indice: number): number {
    const { cantidad, costoUnitario } = this.lineas.at(indice).getRawValue();
    return cantidad * costoUnitario;
  }

  totalDelDocumento(): number {
    return this.lineas.controls.reduce(
      (suma, _, i) => suma + this.subtotal(i),
      0,
    );
  }

  lineasSinSku(): number {
    return this.lineas.controls.filter((l) => !l.getRawValue().skuId).length;
  }

  guardar(): void {
    if (this.formulario.invalid || this.lineas.invalid || this.guardando()) {
      this.formulario.markAllAsTouched();
      this.lineas.markAllAsTouched();
      return;
    }

    const datos = this.formulario.getRawValue();
    const lineas: GuardarLinea[] = this.lineas.controls.map((linea) => {
      const valor = linea.getRawValue();
      return {
        skuId: valor.skuId || null,
        codigoProveedor: valor.codigoProveedor || null,
        cantidad: valor.cantidad,
        costoUnitario: valor.costoUnitario,
      };
    });

    this.guardando.set(true);
    this.error.set(null);
    this.aviso.set(null);

    const actual = this.existente();
    const peticion = actual
      ? this.compras.actualizarDocumento(actual.id, {
          ...datos,
          tipoDocumento: datos.tipoDocumento as never,
          lineas,
        })
      : this.compras.crearDocumento({
          ...datos,
          tipoDocumento: datos.tipoDocumento as never,
          lineas,
        });

    peticion.subscribe({
      next: (documento) => {
        this.guardando.set(false);
        if (actual) {
          this.existente.set(documento);
          this.aviso.set('Borrador guardado.');
        } else {
          this.router.navigate(['/compras/documentos', documento.id]);
        }
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  /** US-12: recién al confirmar la mercadería entra al inventario. */
  confirmar(): void {
    const actual = this.existente();
    if (!actual || this.confirmando()) {
      return;
    }
    this.confirmando.set(true);
    this.error.set(null);
    this.aviso.set(null);

    this.compras.confirmar(actual.id).subscribe({
      next: (resultado) => {
        this.confirmando.set(false);
        this.cargar(resultado.documento);
        this.publicacion.set(resultado.publicacion);
        this.aviso.set(
          'Documento confirmado. La mercadería ya está en el inventario.',
        );
      },
      error: (fallo) => {
        this.confirmando.set(false);
        this.mostrarFallo(fallo);
      },
    });
  }

  /** US-12: anular genera los movimientos inversos de todas las líneas. */
  anular(): void {
    const actual = this.existente();
    const motivo = this.motivoAnulacion.value.trim();
    if (!actual || this.anulando()) {
      return;
    }
    if (!motivo) {
      this.error.set('Escribe el motivo de la anulación.');
      return;
    }

    this.anulando.set(true);
    this.error.set(null);
    this.aviso.set(null);

    this.compras.anularDocumento(actual.id, motivo).subscribe({
      next: (resultado) => {
        this.anulando.set(false);
        this.motivoAnulacion.setValue('');
        this.cargar(resultado.documento);
        this.publicacion.set(resultado.publicacion);
        this.aviso.set(
          'Documento anulado. Se registraron los movimientos inversos.',
        );
      },
      error: (fallo) => {
        this.anulando.set(false);
        this.mostrarFallo(fallo);
      },
    });
  }

  /** US-11: el escaneado del documento. */
  adjuntar(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    const actual = this.existente();
    if (!archivo || !actual) {
      return;
    }

    this.guardando.set(true);
    this.error.set(null);

    this.compras.adjuntar(actual.id, archivo).subscribe({
      next: (documento) => {
        this.existente.set(documento);
        this.guardando.set(false);
        this.aviso.set('Escaneado adjuntado.');
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  eliminar(): void {
    const actual = this.existente();
    if (!actual || this.guardando()) {
      return;
    }
    this.guardando.set(true);
    this.compras.eliminarDocumento(actual.id).subscribe({
      next: () => this.router.navigate(['/compras/documentos']),
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  ngOnDestroy(): void {
    this.destruido.next();
    this.destruido.complete();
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
          ? 'Solo un operador puede registrar documentos.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }
}
