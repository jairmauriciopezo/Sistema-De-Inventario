import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  MovimientoDeReporte,
  MOTIVOS_DE_SALIDA,
  nombreDeMotivo,
  nombreDeOrigen,
} from './salidas.model';
import { SalidasService } from './salidas.service';

/** US-15: "los reportes permiten filtrar los movimientos por motivo". */
@Component({
  selector: 'app-reporte',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, DatePipe, DecimalPipe],
  templateUrl: './reporte.component.html',
  styleUrl: './reporte.component.scss',
})
export class ReporteComponent implements OnInit {
  private readonly salidas = inject(SalidasService);
  private readonly fb = inject(FormBuilder);

  readonly motivos = MOTIVOS_DE_SALIDA;
  readonly nombreDeMotivo = nombreDeMotivo;
  readonly nombreDeOrigen = nombreDeOrigen;

  readonly filtro = this.fb.nonNullable.control('');
  readonly lista = signal<MovimientoDeReporte[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.cargar();
    this.filtro.valueChanges.subscribe(() => this.cargar());
  }

  cargar(): void {
    this.cargando.set(true);
    this.error.set(null);
    this.salidas.reporte(this.filtro.value || null).subscribe({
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

  /** Una salida se lee en rojo, como en un libro llevado a mano. */
  esSalida(movimiento: MovimientoDeReporte): boolean {
    return movimiento.cantidad < 0;
  }
}
