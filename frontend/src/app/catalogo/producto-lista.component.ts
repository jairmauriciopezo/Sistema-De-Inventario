import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Producto } from './producto.model';
import { ProductoService } from './producto.service';

@Component({
  selector: 'app-producto-lista',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './producto-lista.component.html',
  styleUrl: './producto-lista.component.scss',
})
export class ProductoListaComponent implements OnInit {
  private readonly productos = inject(ProductoService);
  private readonly auth = inject(AuthService);
  protected readonly router = inject(Router);

  readonly lista = signal<Producto[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);
  readonly esOperador = this.auth.esOperador;

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando.set(true);
    this.productos.listar().subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar el catálogo. Intenta de nuevo.');
        this.cargando.set(false);
      },
    });
  }

  /** A producto without variants still has one SKU; that is not "1 variante". */
  variantes(producto: Producto): string {
    const conVariante = producto.skus.filter((s) => s.varianteValor);
    if (conVariante.length === 0) {
      return 'Sin variantes';
    }
    return conVariante.map((s) => s.varianteValor).join(', ');
  }
}
