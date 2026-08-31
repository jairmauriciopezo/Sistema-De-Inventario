import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged, switchMap, takeUntil } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { Producto, ProgresoConteo } from './producto.model';
import { ProductoService } from './producto.service';

@Component({
  selector: 'app-producto-lista',
  standalone: true,
  imports: [RouterLink, ReactiveFormsModule],
  templateUrl: './producto-lista.component.html',
  styleUrl: './producto-lista.component.scss',
})
export class ProductoListaComponent implements OnInit, OnDestroy {
  private readonly productos = inject(ProductoService);
  private readonly auth = inject(AuthService);
  protected readonly router = inject(Router);
  private readonly destruido = new Subject<void>();

  readonly lista = signal<Producto[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);
  readonly esOperador = this.auth.esOperador;

  /** US-09: cuántos SKUs ya se contaron y cuántos siguen pendientes. */
  readonly progreso = signal<ProgresoConteo | null>(null);

  /** US-04: la búsqueda filtra mientras se escribe. */
  readonly busqueda = new FormControl('', { nonNullable: true });

  ngOnInit(): void {
    this.busqueda.valueChanges
      .pipe(
        // Una petición por pausa al teclear, no una por tecla.
        debounceTime(200),
        distinctUntilChanged(),
        switchMap((texto) => {
          this.cargando.set(true);
          return this.productos.listar(texto);
        }),
        takeUntil(this.destruido),
      )
      .subscribe({
        next: (lista) => this.recibir(lista),
        error: () => this.fallar(),
      });

    this.cargar();
    this.productos.progresoDelConteo().subscribe({
      next: (progreso) => this.progreso.set(progreso),
      // El avance es informativo: si falla, el catálogo se sigue viendo.
      error: () => this.progreso.set(null),
    });
  }

  ngOnDestroy(): void {
    this.destruido.next();
    this.destruido.complete();
  }

  cargar(): void {
    this.cargando.set(true);
    this.productos.listar(this.busqueda.value).subscribe({
      next: (lista) => this.recibir(lista),
      error: () => this.fallar(),
    });
  }

  limpiar(): void {
    this.busqueda.setValue('');
  }

  private recibir(lista: Producto[]): void {
    this.lista.set(lista);
    this.error.set(null);
    this.cargando.set(false);
  }

  private fallar(): void {
    this.error.set('No se pudo cargar el catálogo. Intenta de nuevo.');
    this.cargando.set(false);
  }

  /** Un producto sin variantes igual tiene un SKU; eso no es "1 variante". */
  variantes(producto: Producto): string {
    const conVariante = producto.skus.filter((s) => s.varianteValor);
    if (conVariante.length === 0) {
      return 'Sin variantes';
    }
    return conVariante.map((s) => s.varianteValor).join(', ');
  }
}
