import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  EstadoDeCuenta,
  nombreDeCierre,
  nombreDeDestino,
} from './prestamos.model';
import { PrestamosService } from './prestamos.service';

/** US-19: todo lo pendiente con una persona o tienda, de una sola vez. */
@Component({
  selector: 'app-estado-cuenta',
  standalone: true,
  imports: [RouterLink, DecimalPipe],
  templateUrl: './estado-cuenta.component.html',
  styleUrl: './estado-cuenta.component.scss',
})
export class EstadoCuentaComponent implements OnInit {
  private readonly prestamos = inject(PrestamosService);
  private readonly ruta = inject(ActivatedRoute);

  readonly nombreDeCierre = nombreDeCierre;
  readonly nombreDeDestino = nombreDeDestino;

  readonly estado = signal<EstadoDeCuenta | null>(null);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.ruta.paramMap.subscribe((parametros) => {
      const id = parametros.get('id');
      if (!id) {
        return;
      }
      this.cargando.set(true);
      this.prestamos.estadoDeCuenta(id).subscribe({
        next: (estado) => {
          this.estado.set(estado);
          this.cargando.set(false);
        },
        error: () => {
          this.error.set('No se pudo cargar el estado de cuenta.');
          this.cargando.set(false);
        },
      });
    });
  }
}
