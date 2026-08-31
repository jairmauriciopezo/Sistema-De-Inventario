import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Movimiento, ProductoDetalle, SkuDetalle } from './producto.model';
import { ProductoService } from './producto.service';

/** US-04: la ficha de un producto. Solo lectura. */
@Component({
  selector: 'app-producto-ficha',
  standalone: true,
  imports: [RouterLink, DecimalPipe, DatePipe],
  templateUrl: './producto-ficha.component.html',
  styleUrl: './producto-ficha.component.scss',
})
export class ProductoFichaComponent implements OnInit {
  private readonly productos = inject(ProductoService);
  private readonly auth = inject(AuthService);
  private readonly ruta = inject(ActivatedRoute);

  readonly esOperador = this.auth.esOperador;
  readonly producto = signal<ProductoDetalle | null>(null);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);

  /** Historial abierto: se pide al desplegarlo, no antes. */
  readonly skuAbierto = signal<string | null>(null);
  readonly historial = signal<Movimiento[]>([]);
  readonly cargandoHistorial = signal(false);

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
    this.historial.set([]);
    this.cargandoHistorial.set(true);

    this.productos.historial(sku.id).subscribe({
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

  etiqueta(sku: SkuDetalle): string {
    return sku.varianteValor ? `${sku.varianteNombre}: ${sku.varianteValor}` : 'Sin variantes';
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
