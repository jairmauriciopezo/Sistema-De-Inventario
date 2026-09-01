import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Canal, Publicacion } from './canales.model';
import { CanalesService } from './canales.service';

/** US-25: "un reporte que ordena los productos por margen en cada canal". */
@Component({
  selector: 'app-margenes',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe],
  templateUrl: './margenes.component.html',
  styleUrl: './margenes.component.scss',
})
export class MargenesComponent implements OnInit {
  private readonly canales = inject(CanalesService);
  private readonly fb = inject(FormBuilder);

  readonly filtro = this.fb.nonNullable.control('');
  readonly lista = signal<Publicacion[]>([]);
  readonly canalesDisponibles = signal<Canal[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.canales.listar().subscribe({
      next: (lista) => this.canalesDisponibles.set(lista),
      error: () => this.error.set('No se pudieron cargar los canales.'),
    });

    this.cargar();
    this.filtro.valueChanges.subscribe(() => this.cargar());
  }

  cargar(): void {
    this.cargando.set(true);
    this.error.set(null);
    this.canales.margenes(this.filtro.value || null).subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar el reporte.');
        this.cargando.set(false);
      },
    });
  }

  /** US-25: "un margen negativo se resalta visualmente". */
  esNegativo(publicacion: Publicacion): boolean {
    return publicacion.margen !== null && publicacion.margen < 0;
  }

  /** Cuántos están vendiendo a pérdida ahora mismo. */
  negativos(): number {
    return this.lista().filter((p) => this.esNegativo(p)).length;
  }

  /** Los que todavía no tienen margen porque falta el precio o el costo. */
  sinMargen(): number {
    return this.lista().filter((p) => p.margen === null).length;
  }
}
