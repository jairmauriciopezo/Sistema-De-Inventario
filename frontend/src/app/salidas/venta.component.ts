import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  Subject,
  debounceTime,
  distinctUntilChanged,
  filter,
  switchMap,
  takeUntil,
} from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import { ComprasService } from '../compras/compras.service';
import { SkuBusqueda } from '../compras/compras.model';
import { SkuVenta } from './salidas.model';
import { SalidasService } from './salidas.service';

/**
 * US-16: venta en mostrador, con el cliente esperando.
 *
 * <p>El criterio de las tres acciones manda sobre todo lo demás: escanear y
 * confirmar son dos; buscar por texto, elegir y confirmar son tres. La cantidad
 * arranca en 1 para no gastar una.
 */
@Component({
  selector: 'app-venta',
  standalone: true,
  imports: [ReactiveFormsModule],
  templateUrl: './venta.component.html',
  styleUrl: './venta.component.scss',
})
export class VentaComponent implements OnInit, OnDestroy {
  private readonly salidas = inject(SalidasService);
  private readonly compras = inject(ComprasService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly destruido = new Subject<void>();

  private readonly campo = viewChild<ElementRef<HTMLInputElement>>('entrada');

  readonly esOperador = this.auth.esOperador;
  readonly busqueda = this.fb.nonNullable.control('');
  readonly cantidad = this.fb.nonNullable.control(1);

  /** Resultados de la búsqueda por texto. */
  readonly resultados = signal<SkuBusqueda[]>([]);

  /**
   * US-16: cuando el UPC escaneado cae en más de un SKU hay que elegir. Estos
   * ya vienen con foto y stock, así que elegir uno no pide nada más.
   */
  readonly opcionesDelEscaneo = signal<SkuVenta[]>([]);

  readonly elegido = signal<SkuVenta | null>(null);
  readonly buscando = signal(false);
  readonly vendiendo = signal(false);
  readonly error = signal<string | null>(null);
  readonly vendido = signal<{
    sku: string;
    cantidad: number;
    stock: number;
  } | null>(null);

  ngOnInit(): void {
    this.busqueda.valueChanges
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        // Un código de barras lo resuelve alEnviar() por UPC. Buscarlo también
        // como texto hacía que la respuesta lenta llegara después del escaneo y
        // borrara las opciones que el operador tenía que elegir.
        filter((texto) => !this.pareceCodigo(texto)),
        switchMap((texto) => this.compras.buscarSkus(texto)),
        takeUntil(this.destruido),
      )
      .subscribe({
        next: (skus) => {
          this.opcionesDelEscaneo.set([]);
          this.resultados.set(this.busqueda.value.trim() ? skus : []);
        },
        error: () => this.resultados.set([]),
      });
  }

  ngOnDestroy(): void {
    this.destruido.next();
    this.destruido.complete();
  }

  /**
   * Una pistola de códigos de barras teclea los dígitos y manda Enter. Un texto
   * que solo tiene dígitos y es largo es un código, no un nombre: eso se
   * resuelve por UPC, que es otra intención que buscar por texto.
   */
  alEnviar(): void {
    const texto = this.busqueda.value.trim();
    if (!texto) {
      return;
    }

    if (!this.pareceCodigo(texto)) {
      // Con un solo resultado de texto, Enter lo elige: una acción menos.
      const unico = this.resultados();
      if (unico.length === 1) {
        this.elegirDeLaBusqueda(unico[0]);
      }
      return;
    }

    this.buscando.set(true);
    this.error.set(null);
    this.salidas.porUpc(texto).subscribe({
      next: (skus) => {
        this.buscando.set(false);
        this.resultados.set([]);
        if (skus.length === 0) {
          this.error.set(`Ningún producto tiene el código ${texto}.`);
          this.opcionesDelEscaneo.set([]);
        } else if (skus.length === 1) {
          // Escanear y confirmar: dos acciones.
          this.opcionesDelEscaneo.set([]);
          this.seleccionar(skus[0]);
        } else {
          // US-16: el UPC se repite entre variantes y hay que elegir.
          this.opcionesDelEscaneo.set(skus);
        }
      },
      error: () => {
        this.buscando.set(false);
        this.error.set('No se pudo leer el código. Intenta de nuevo.');
      },
    });
  }

  /** Solo dígitos y largo: eso es un escaneo, no el nombre de un producto. */
  private pareceCodigo(texto: string): boolean {
    return /^\d{8,}$/.test(texto.trim());
  }

  elegirDeLaBusqueda(sku: SkuBusqueda): void {
    // La búsqueda por texto no trae foto ni stock: se piden al elegir, que no
    // cuenta como una acción del operador.
    this.buscando.set(true);
    this.salidas.paraVenta(sku.id).subscribe({
      next: (venta) => {
        this.buscando.set(false);
        this.seleccionar(venta);
      },
      error: () => {
        this.buscando.set(false);
        this.error.set('No se pudo cargar ese producto.');
      },
    });
  }

  seleccionar(sku: SkuVenta): void {
    this.elegido.set(sku);
    this.opcionesDelEscaneo.set([]);
    this.resultados.set([]);
    this.cantidad.setValue(1);
    this.error.set(null);
    this.vendido.set(null);
  }

  cambiar(): void {
    this.elegido.set(null);
    this.busqueda.setValue('');
    this.enfocar();
  }

  vender(): void {
    const sku = this.elegido();
    const cantidad = this.cantidad.value;
    if (!sku || this.vendiendo()) {
      return;
    }
    if (!cantidad || cantidad < 1) {
      this.error.set('La cantidad debe ser al menos 1.');
      return;
    }
    if (cantidad > sku.stock) {
      // El backend lo rechaza igual; decirlo acá ahorra el viaje con el
      // cliente esperando.
      this.error.set(`Solo quedan ${sku.stock}.`);
      return;
    }

    this.vendiendo.set(true);
    this.error.set(null);

    this.salidas
      .registrar(sku.id, { tipo: 'SALIDA_VENTA_PRESENCIAL', cantidad })
      .subscribe({
        next: (resultado) => {
          this.vendiendo.set(false);
          this.vendido.set({
            sku: sku.sku,
            cantidad,
            stock: resultado.stockResultante,
          });
          // Listo para el siguiente cliente sin tocar nada.
          this.elegido.set(null);
          this.busqueda.setValue('');
          this.enfocar();
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  private enfocar(): void {
    queueMicrotask(() => this.campo()?.nativeElement.focus());
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.vendiendo.set(false);
    const cuerpo = fallo.error as ErrorApi | null;
    this.error.set(
      cuerpo?.mensaje ??
        (fallo.status === 403
          ? 'Solo un operador puede registrar ventas.'
          : 'No se pudo registrar la venta. Intenta de nuevo.'),
    );
  }
}
