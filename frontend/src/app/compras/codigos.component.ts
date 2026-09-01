import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  Subject,
  debounceTime,
  distinctUntilChanged,
  switchMap,
  takeUntil,
} from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import { Mapeo, Proveedor, SkuBusqueda } from './compras.model';
import { ComprasService } from './compras.service';

/** US-13: consultar y editar las equivalencias guardadas de un proveedor. */
@Component({
  selector: 'app-codigos',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './codigos.component.html',
  styleUrl: './codigos.component.scss',
})
export class CodigosComponent implements OnInit, OnDestroy {
  private readonly compras = inject(ComprasService);
  private readonly auth = inject(AuthService);
  private readonly ruta = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  private readonly destruido = new Subject<void>();

  readonly esOperador = this.auth.esOperador;
  readonly proveedor = signal<Proveedor | null>(null);
  readonly lista = signal<Mapeo[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);
  readonly guardando = signal(false);

  /** El código que se está editando, o '' para uno nuevo. */
  readonly editando = signal<string | null>(null);

  readonly formulario = this.fb.nonNullable.group({
    codigoProveedor: ['', Validators.required],
    skuId: ['', Validators.required],
    sku: [''],
  });

  readonly busqueda = this.fb.nonNullable.control('');
  readonly resultados = signal<SkuBusqueda[]>([]);

  private proveedorId = '';

  ngOnInit(): void {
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
      this.proveedorId = parametros.get('id') ?? '';
      this.compras.verProveedor(this.proveedorId).subscribe({
        next: (proveedor) => this.proveedor.set(proveedor),
        error: () => this.error.set('No se pudo cargar el proveedor.'),
      });
      this.cargar();
    });
  }

  ngOnDestroy(): void {
    this.destruido.next();
    this.destruido.complete();
  }

  cargar(): void {
    this.cargando.set(true);
    this.compras.codigosDe(this.proveedorId).subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudieron cargar las equivalencias.');
        this.cargando.set(false);
      },
    });
  }

  nuevo(): void {
    this.editando.set(this.editando() === '' ? null : '');
    this.limpiar();
    this.formulario.reset({ codigoProveedor: '', skuId: '', sku: '' });
    this.resultados.set([]);
    this.busqueda.setValue('', { emitEvent: false });
  }

  editar(mapeo: Mapeo): void {
    this.editando.set(this.editando() === mapeo.id ? null : mapeo.id);
    this.limpiar();
    this.formulario.reset({
      codigoProveedor: mapeo.codigoProveedor,
      skuId: mapeo.skuId,
      sku: mapeo.sku,
    });
    this.resultados.set([]);
    this.busqueda.setValue('', { emitEvent: false });
  }

  elegirSku(sku: SkuBusqueda): void {
    this.formulario.patchValue({ skuId: sku.id, sku: sku.sku });
    this.resultados.set([]);
    this.busqueda.setValue('', { emitEvent: false });
  }

  guardar(): void {
    if (this.formulario.invalid || this.guardando()) {
      this.formulario.markAllAsTouched();
      return;
    }

    const { codigoProveedor, skuId } = this.formulario.getRawValue();
    this.guardando.set(true);
    this.limpiar();

    // US-13: siempre es un PUT. El backend reemplaza la relación anterior de
    // ese código en lugar de agregar una segunda.
    this.compras
      .guardarCodigo(this.proveedorId, codigoProveedor, skuId)
      .subscribe({
        next: () => {
          this.editando.set(null);
          this.guardando.set(false);
          this.aviso.set('Equivalencia guardada.');
          this.cargar();
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  eliminar(mapeo: Mapeo): void {
    if (this.guardando()) {
      return;
    }
    this.guardando.set(true);
    this.limpiar();

    this.compras.eliminarCodigo(this.proveedorId, mapeo.id).subscribe({
      next: () => {
        this.guardando.set(false);
        this.aviso.set('Equivalencia eliminada.');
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
          ? 'Solo un operador puede editar las equivalencias.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }
}
