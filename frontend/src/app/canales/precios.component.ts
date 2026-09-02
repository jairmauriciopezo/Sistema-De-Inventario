import { DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  OnDestroy,
  OnInit,
  effect,
  inject,
  signal,
} from '@angular/core';
import {
  FormBuilder,
  FormControl,
  FormGroup,
  FormRecord,
  ReactiveFormsModule,
} from '@angular/forms';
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
import { ComprasService } from '../compras/compras.service';
import { SkuBusqueda, CambioDePublicacion } from '../compras/compras.model';
import { SalidasService } from '../salidas/salidas.service';
import { SkuVenta } from '../salidas/salidas.model';
import { CanalEditado, Publicacion } from './canales.model';
import { CanalesService } from './canales.service';

/** Un input numérico vaciado llega como cadena vacía, no como null. */
function vacio(valor: unknown): boolean {
  return valor === null || valor === undefined || valor === '';
}

/** Una fila de la tabla: lo editable de un canal. */
type FilaDeCanal = FormGroup<{
  cantidad: FormControl<number | null>;
  precio: FormControl<number | null>;
}>;

/**
 * US-24: precio y cantidad de los tres canales desde una sola pantalla.
 *
 * <p>Lo que se muestra al guardar es lo que quedó en cola, no un acuse de la
 * plataforma: el envío lo hace el trabajador de US-21 después, y decir "enviado
 * con éxito" antes de que ocurra sería inventarlo.
 */
@Component({
  selector: 'app-precios',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe],
  templateUrl: './precios.component.html',
  styleUrl: './precios.component.scss',
})
export class PreciosComponent implements OnInit, OnDestroy {
  private readonly canales = inject(CanalesService);
  private readonly compras = inject(ComprasService);
  private readonly salidas = inject(SalidasService);
  private readonly auth = inject(AuthService);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  private readonly destruido = new Subject<void>();

  readonly esOperador = this.auth.esOperador;

  /** El SKU elegido, con foto, nombre y stock real. */
  readonly sku = signal<SkuVenta | null>(null);
  readonly publicaciones = signal<Publicacion[]>([]);
  readonly cargando = signal(false);
  readonly guardando = signal(false);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);

  /** US-24: lo que quedó en cola al guardar. Lo envía el trabajador de US-21. */
  readonly porEnviar = signal<CambioDePublicacion[]>([]);

  /** Regla 4: publicar más que el stock hay que confirmarlo a propósito. */
  readonly pidiendoConfirmacion = signal<string | null>(null);

  /** El buscador, para llegar a un SKU sin pasar por el catálogo. */
  readonly busqueda = this.fb.nonNullable.control('');
  readonly resultados = signal<SkuBusqueda[]>([]);

  /** Un control por canal: cantidad y precio. */
  readonly formulario = new FormRecord<FilaDeCanal>({});

  constructor() {
    // Reactive forms ignora [disabled] en el template y avisa por consola: el
    // estado de un control se decide acá. Un consultor mira los números sin
    // poder escribirlos.
    effect(() => this.aplicarPermiso());
  }

  private aplicarPermiso(): void {
    if (this.esOperador()) {
      this.formulario.enable({ emitEvent: false });
    } else {
      this.formulario.disable({ emitEvent: false });
    }
  }

  ngOnInit(): void {
    this.busqueda.valueChanges
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        switchMap((texto) => this.compras.buscarSkus(texto)),
        takeUntil(this.destruido),
      )
      .subscribe({
        next: (skus) =>
          this.resultados.set(this.busqueda.value.trim() ? skus : []),
        error: () => this.resultados.set([]),
      });

    this.ruta.paramMap.subscribe((parametros) => {
      const id = parametros.get('id');
      if (id) {
        this.cargar(id);
      }
    });
  }

  ngOnDestroy(): void {
    this.destruido.next();
    this.destruido.complete();
  }

  elegirSku(sku: SkuBusqueda): void {
    this.resultados.set([]);
    this.busqueda.setValue('', { emitEvent: false });
    this.router.navigate(['/precios', sku.id]);
  }

  /**
   * Recarga el SKU y sus canales. Al volver de un guardado se conserva lo que
   * se acaba de informar: borrar el aviso y el panel de envío al refrescar
   * dejaba al operador sin ninguna señal de que su cambio entró.
   */
  private cargar(skuId: string, conservarResultado = false): void {
    this.cargando.set(true);
    if (!conservarResultado) {
      this.limpiar();
      this.porEnviar.set([]);
    }

    this.salidas.paraVenta(skuId).subscribe({
      next: (sku) => this.sku.set(sku),
      error: () => this.error.set('No se pudo cargar el producto.'),
    });

    this.canales.publicacionesDeSku(skuId).subscribe({
      next: (lista) => {
        this.publicaciones.set(lista);
        this.cargando.set(false);
        this.armarFormulario(lista);
      },
      error: () => {
        this.error.set('No se pudieron cargar los canales.');
        this.cargando.set(false);
      },
    });
  }

  private armarFormulario(publicaciones: Publicacion[]): void {
    for (const control of Object.keys(this.formulario.controls)) {
      this.formulario.removeControl(control);
    }
    for (const p of publicaciones) {
      this.formulario.addControl(
        p.canalId,
        new FormGroup({
          // La cantidad editable ES el tope: son el mismo número, no dos.
          cantidad: new FormControl<number | null>(p.tope),
          precio: new FormControl<number | null>(p.precio),
        }),
      );
    }
    // Los controles nacen después del effect, así que el permiso se aplica
    // otra vez sobre los recién creados.
    this.aplicarPermiso();
  }

  /** US-24: "una acción para replicar el mismo valor en los tres canales". */
  replicar(campo: 'cantidad' | 'precio', canalId: string): void {
    const valor =
      this.formulario.controls[canalId]?.getRawValue()[campo] ?? null;
    for (const otro of this.publicaciones()) {
      this.formulario.controls[otro.canalId]?.patchValue({ [campo]: valor });
    }
    this.aviso.set(
      campo === 'precio'
        ? 'Precio replicado en los tres canales.'
        : 'Cantidad replicada en los tres canales.',
    );
  }

  /** Solo viajan los canales cuyo valor cambió respecto de lo guardado. */
  private editados(): CanalEditado[] {
    return this.publicaciones()
      .map((p) => {
        const valores = this.formulario.controls[p.canalId]?.getRawValue();
        if (!valores) {
          return null;
        }
        const cantidad = vacio(valores.cantidad)
          ? null
          : Number(valores.cantidad);
        const precio = vacio(valores.precio) ? null : Number(valores.precio);
        if (cantidad === p.tope && precio === p.precio) {
          return null;
        }
        return { canalId: p.canalId, cantidad, precio };
      })
      .filter((c): c is CanalEditado => c !== null);
  }

  hayCambios(): boolean {
    return this.editados().length > 0;
  }

  /** Vista previa: la advertencia sale antes de mandar nada. */
  sobreStock(): number | null {
    const stock = this.sku()?.stock ?? 0;
    const excedido = this.editados().find(
      (c) => c.cantidad !== null && c.cantidad > stock,
    );
    return excedido?.cantidad ?? null;
  }

  guardar(confirmando = false): void {
    const actual = this.sku();
    const canales = this.editados();
    if (!actual || this.guardando()) {
      return;
    }
    if (canales.length === 0) {
      this.error.set('No cambiaste nada todavía.');
      return;
    }

    this.guardando.set(true);
    this.limpiar();
    this.porEnviar.set([]);

    this.canales
      .guardarCanales(actual.id, { canales, confirmaSobreStock: confirmando })
      .subscribe({
        next: (resultado) => {
          this.guardando.set(false);
          this.pidiendoConfirmacion.set(null);
          this.porEnviar.set(resultado.porEnviar);
          const cuantos = resultado.canales.length;
          this.aviso.set(
            cuantos === 1
              ? '1 canal guardado.'
              : `${cuantos} canales guardados.`,
          );
          this.cargar(actual.id, true);
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  confirmarSobreStock(): void {
    this.guardar(true);
  }

  cancelarConfirmacion(): void {
    this.pidiendoConfirmacion.set(null);
    this.error.set(null);
  }

  private limpiar(): void {
    this.error.set(null);
    this.aviso.set(null);
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.guardando.set(false);
    const cuerpo = fallo.error as ErrorApi | null;

    // Regla 4: el backend pide confirmación explícita, y la pantalla la ofrece
    // en lugar de dejar al operador con un error que no sabe cómo superar.
    if (fallo.status === 409 && cuerpo?.mensaje?.includes('Confirma')) {
      this.pidiendoConfirmacion.set(cuerpo.mensaje);
      return;
    }

    if (cuerpo?.campos?.length) {
      this.error.set(cuerpo.campos.map((c) => c.mensaje).join(' '));
      return;
    }
    this.error.set(
      cuerpo?.mensaje ??
        (fallo.status === 403
          ? 'Solo un operador puede editar precios y cantidades.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }
}
