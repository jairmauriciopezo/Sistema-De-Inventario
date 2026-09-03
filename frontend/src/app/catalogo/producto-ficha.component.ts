import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { MOTIVOS_DE_SALIDA, MotivoDeSalida } from '../salidas/salidas.model';
import { SalidasService } from '../salidas/salidas.service';
import {
  ErrorApi,
  Movimiento,
  ProductoDetalle,
  SkuDetalle,
} from './producto.model';
import { ProductoService } from './producto.service';

/** US-04: la ficha de un producto. Solo lectura. */
@Component({
  selector: 'app-producto-ficha',
  standalone: true,
  imports: [RouterLink, DecimalPipe, DatePipe, ReactiveFormsModule],
  templateUrl: './producto-ficha.component.html',
  styleUrl: './producto-ficha.component.scss',
})
export class ProductoFichaComponent implements OnInit {
  private readonly productos = inject(ProductoService);
  private readonly auth = inject(AuthService);
  private readonly salidas = inject(SalidasService);
  private readonly ruta = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  readonly esOperador = this.auth.esOperador;
  readonly producto = signal<ProductoDetalle | null>(null);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);

  /** Historial abierto: se pide al desplegarlo, no antes. */
  readonly skuAbierto = signal<string | null>(null);
  readonly historial = signal<Movimiento[]>([]);
  readonly cargandoHistorial = signal(false);

  /** US-36: rango de fechas, tipo de movimiento y canal. */
  readonly filtro = this.fb.group({
    desde: [null as string | null],
    hasta: [null as string | null],
    tipo: [null as string | null],
    canal: [null as string | null],
  });

  /** Los del backlog, en el orden en que ocurren en el negocio. */
  readonly tipos = [
    'INVENTARIO_INICIAL',
    'ENTRADA_COMPRA',
    'ENTRADA_DEVOLUCION_PRESTAMO',
    'AJUSTE_CONTEO',
    'SALIDA_VENTA_PRESENCIAL',
    'SALIDA_PRESTAMO',
    'SALIDA_MERMA',
    'SALIDA_USO_INTERNO',
  ];

  /** No es la tabla `canal`: es el origen del movimiento, un hecho histórico. */
  readonly canales = ['INTERNO', 'PRESENCIAL', 'WEB', 'FALABELLA', 'RIPLEY'];

  /** US-09: qué SKU está registrando su inventario inicial ahora mismo. */
  readonly contando = signal<string | null>(null);
  readonly conteo = this.fb.nonNullable.group({
    cantidad: [0, [Validators.required, Validators.min(0)]],
    // US-10: obligatorio en cuanto la cantidad sea mayor que cero; el
    // validador vive en exigeCosto() porque depende de la cantidad.
    costoUnitario: [null as number | null],
    ocurridoEn: [''],
  });

  /** US-08: qué SKU se está ajustando por conteo. */
  readonly ajustando = signal<string | null>(null);
  readonly ajuste = this.fb.nonNullable.group({
    cantidadContada: [0, [Validators.required, Validators.min(0)]],
    motivo: ['', Validators.required],
    costoUnitario: [null as number | null],
  });

  /** US-15: qué SKU está registrando una salida manual. */
  readonly sacando = signal<string | null>(null);
  readonly motivos = MOTIVOS_DE_SALIDA;
  readonly salida = this.fb.nonNullable.group({
    tipo: ['SALIDA_MERMA' as MotivoDeSalida, Validators.required],
    cantidad: [1, [Validators.required, Validators.min(1)]],
    nota: [''],
  });

  /** US-07: qué movimiento se está anulando. */
  readonly anulando = signal<string | null>(null);
  readonly anulacion = this.fb.nonNullable.group({
    motivo: ['', Validators.required],
  });

  readonly guardando = signal(false);
  readonly aviso = signal<string | null>(null);

  ngOnInit(): void {
    this.ruta.paramMap.subscribe((parametros) => {
      const id = parametros.get('id');
      if (!id) {
        return;
      }

      this.cargando.set(true);
      this.skuAbierto.set(null);
      this.productos.detalle(id).subscribe({
        next: (producto) => {
          this.producto.set(producto);
          this.cargando.set(false);
        },
        error: () => {
          this.error.set('No se pudo cargar el producto.');
          this.cargando.set(false);
        },
      });
    });
  }

  alternarHistorial(sku: SkuDetalle): void {
    if (this.skuAbierto() === sku.id) {
      this.skuAbierto.set(null);
      return;
    }

    this.skuAbierto.set(sku.id);
    // Abrir otro SKU con el filtro del anterior puesto haría creer que ese SKU
    // no tiene movimientos.
    this.filtro.reset({ desde: null, hasta: null, tipo: null, canal: null });
    this.cargarHistorial(sku.id);
  }

  /** US-36: el historial con los filtros que estén puestos. */
  cargarHistorial(skuId: string): void {
    this.historial.set([]);
    this.cargandoHistorial.set(true);

    this.productos.historial(skuId, this.filtro.getRawValue()).subscribe({
      next: (movimientos) => {
        this.historial.set(movimientos);
        this.cargandoHistorial.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar el historial.');
        this.cargandoHistorial.set(false);
      },
    });
  }

  limpiarFiltro(skuId: string): void {
    this.filtro.reset({ desde: null, hasta: null, tipo: null, canal: null });
    this.cargarHistorial(skuId);
  }

  hayFiltro(): boolean {
    return Object.values(this.filtro.getRawValue()).some((valor) => !!valor);
  }

  /** US-36: "el historial se puede exportar a Excel", con el mismo recorte. */
  urlDeExcel(skuId: string): string {
    return this.productos.urlDeHistorialExcel(skuId, this.filtro.getRawValue());
  }

  /**
   * US-36: "las anulaciones aparecen enlazadas a su movimiento original".
   *
   * <p>Devuelve el original si está a la vista. Con un filtro puesto puede no
   * estarlo, y entonces la fila solo dice que es una anulación: inventar el
   * nombre de algo que no se cargó sería peor que no decirlo.
   */
  originalDe(movimiento: Movimiento): Movimiento | null {
    if (!movimiento.anulaA) {
      return null;
    }
    return this.porId().get(movimiento.anulaA) ?? null;
  }

  /**
   * El historial indexado. La plantilla llama a originalDe() por fila y en cada
   * ciclo de detección: recorrer la lista entera ahí dentro es cuadrático sobre
   * una tabla que crece con cada venta.
   */
  private readonly porId = computed(
    () => new Map(this.historial().map((m) => [m.id, m])),
  );

  // --- US-09: inventario inicial ---------------------------------------

  abrirConteo(sku: SkuDetalle): void {
    this.contando.set(this.contando() === sku.id ? null : sku.id);
    this.ajustando.set(null);
    this.sacando.set(null);
    this.anulando.set(null);
    this.error.set(null);
    this.aviso.set(null);
    this.conteo.reset({ cantidad: 0, costoUnitario: null, ocurridoEn: '' });
  }

  registrarConteo(sku: SkuDetalle): void {
    if (this.conteo.invalid || this.guardando()) {
      this.conteo.markAllAsTouched();
      return;
    }

    const { cantidad, costoUnitario, ocurridoEn } = this.conteo.getRawValue();
    if (cantidad > 0 && (costoUnitario === null || costoUnitario < 0)) {
      // US-10: sin esto el backend responde 409 y el operador pierde el conteo.
      this.error.set('Indica el costo unitario de lo que contaste.');
      return;
    }

    this.guardando.set(true);
    this.error.set(null);

    this.productos
      // Una fecha en blanco es «ahora»; el backend decide, no el navegador.
      .registrarInventarioInicial(
        sku.id,
        cantidad,
        cantidad > 0 ? costoUnitario : null,
        ocurridoEn ? `${ocurridoEn}T12:00:00Z` : null,
      )
      .subscribe({
        next: () => {
          this.contando.set(null);
          this.guardando.set(false);
          this.aviso.set('Inventario inicial registrado.');
          this.recargar(sku.id);
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  // --- US-08: ajuste por conteo -------------------------------------------

  abrirAjuste(sku: SkuDetalle): void {
    this.ajustando.set(this.ajustando() === sku.id ? null : sku.id);
    this.contando.set(null);
    this.sacando.set(null);
    this.anulando.set(null);
    this.error.set(null);
    this.aviso.set(null);
    this.ajuste.reset({
      cantidadContada: sku.stock,
      motivo: '',
      costoUnitario: null,
    });
  }

  /**
   * Vista previa para quien escribe, nada más. La diferencia que vale es la que
   * calcula el backend contra el stock del momento.
   */
  diferenciaPrevista(sku: SkuDetalle): number {
    return this.ajuste.getRawValue().cantidadContada - sku.stock;
  }

  registrarAjuste(sku: SkuDetalle): void {
    if (this.ajuste.invalid || this.guardando()) {
      this.ajuste.markAllAsTouched();
      return;
    }

    const { cantidadContada, motivo, costoUnitario } =
      this.ajuste.getRawValue();
    // US-10: solo se pide cuando el conteo encuentra de más. La pantalla ya
    // conoce el stock registrado, así que lo sabe antes de mandar.
    if (
      this.diferenciaPrevista(sku) > 0 &&
      (costoUnitario === null || costoUnitario < 0)
    ) {
      this.error.set(
        'Contaste más de lo registrado. Indica el costo unitario de lo que sobra.',
      );
      return;
    }

    this.guardando.set(true);
    this.error.set(null);

    this.productos
      .ajustarPorConteo(sku.id, cantidadContada, motivo, costoUnitario)
      .subscribe({
        next: (resultado) => {
          this.ajustando.set(null);
          this.guardando.set(false);
          this.aviso.set(
            resultado.movimiento
              ? `Ajuste registrado: ${this.signo(resultado.diferencia)} unidades.`
              : 'Lo contado coincide con lo registrado. No se generó ningún movimiento.',
          );
          this.recargar(sku.id);
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  // --- US-15: salida manual con motivo ------------------------------------

  abrirSalida(sku: SkuDetalle): void {
    this.sacando.set(this.sacando() === sku.id ? null : sku.id);
    this.contando.set(null);
    this.ajustando.set(null);
    this.anulando.set(null);
    this.error.set(null);
    this.aviso.set(null);
    this.salida.reset({ tipo: 'SALIDA_MERMA', cantidad: 1, nota: '' });
  }

  registrarSalida(sku: SkuDetalle): void {
    if (this.guardando()) {
      return;
    }

    // El [max] del input agrega un validador de Angular, así que un formulario
    // inválido es casi siempre "pediste más de lo que hay". Sin este mensaje el
    // operador clickeaba y no pasaba absolutamente nada.
    if (this.salida.invalid) {
      this.salida.markAllAsTouched();
      this.error.set(
        this.salida.controls.cantidad.hasError('max')
          ? `No hay stock suficiente: quedan ${sku.stock}.`
          : 'Revisa el motivo y la cantidad antes de registrar la salida.',
      );
      return;
    }

    const { tipo, cantidad, nota } = this.salida.getRawValue();

    this.guardando.set(true);
    this.error.set(null);

    this.salidas
      .registrar(sku.id, { tipo, cantidad, nota: nota.trim() || null })
      .subscribe({
        next: (resultado) => {
          this.sacando.set(null);
          this.guardando.set(false);
          this.aviso.set(
            `Salida registrada. Quedan ${resultado.stockResultante}.`,
          );
          this.recargar(sku.id);
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  // --- US-07: anulación --------------------------------------------------

  puedeAnular(movimiento: Movimiento): boolean {
    // Ni lo ya anulado ni una anulación: la corrección de una anulación es
    // volver a registrar el movimiento.
    return !movimiento.anulado && movimiento.anulaA === null;
  }

  abrirAnulacion(movimiento: Movimiento): void {
    this.anulando.set(this.anulando() === movimiento.id ? null : movimiento.id);
    this.error.set(null);
    this.aviso.set(null);
    this.anulacion.reset({ motivo: '' });
  }

  confirmarAnulacion(movimiento: Movimiento, sku: SkuDetalle): void {
    if (this.anulacion.invalid || this.guardando()) {
      this.anulacion.markAllAsTouched();
      return;
    }

    this.guardando.set(true);
    this.error.set(null);

    this.productos
      .anular(movimiento.id, this.anulacion.getRawValue().motivo)
      .subscribe({
        next: () => {
          this.anulando.set(null);
          this.guardando.set(false);
          this.aviso.set(
            'Movimiento anulado. El original sigue en el historial.',
          );
          this.recargar(sku.id);
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  /** Tras escribir un movimiento, el stock y el historial cambiaron los dos. */
  private recargar(skuId: string): void {
    const actual = this.producto();
    if (!actual) {
      return;
    }
    this.productos
      .detalle(actual.id)
      .subscribe((fresco) => this.producto.set(fresco));
    if (this.skuAbierto() === skuId) {
      this.productos
        .historial(skuId, this.filtro.getRawValue())
        .subscribe((movimientos) => this.historial.set(movimientos));
    }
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
          ? 'Solo un operador puede registrar movimientos.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }

  etiqueta(sku: SkuDetalle): string {
    return sku.varianteValor
      ? `${sku.varianteNombre}: ${sku.varianteValor}`
      : 'Sin variantes';
  }

  /** Los tipos del backlog, escritos como los lee una persona. */
  nombreDeTipo(tipo: string): string {
    const nombres: Record<string, string> = {
      INVENTARIO_INICIAL: 'Inventario inicial',
      AJUSTE_CONTEO: 'Ajuste por conteo',
      ENTRADA_COMPRA: 'Compra',
      ENTRADA_DEVOLUCION_PRESTAMO: 'Devolución de préstamo',
      SALIDA_VENTA_PRESENCIAL: 'Venta presencial',
      SALIDA_PRESTAMO: 'Préstamo',
      SALIDA_MERMA: 'Merma o daño',
      SALIDA_USO_INTERNO: 'Uso interno',
    };
    return nombres[tipo] ?? tipo;
  }

  signo(cantidad: number): string {
    return cantidad > 0 ? `+${cantidad}` : `${cantidad}`;
  }
}
