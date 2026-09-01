import { DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Documento, nombreDeEstado, nombreDeTipo } from './compras.model';
import { ComprasService } from './compras.service';

/** US-11: la lista de documentos de ingreso. */
@Component({
  selector: 'app-documentos',
  standalone: true,
  imports: [RouterLink, DecimalPipe],
  templateUrl: './documentos.component.html',
  styleUrl: './documentos.component.scss',
})
export class DocumentosComponent implements OnInit {
  private readonly compras = inject(ComprasService);
  private readonly auth = inject(AuthService);
  protected readonly router = inject(Router);

  readonly esOperador = this.auth.esOperador;
  readonly lista = signal<Documento[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);

  readonly nombreDeEstado = nombreDeEstado;
  readonly nombreDeTipo = nombreDeTipo;

  ngOnInit(): void {
    this.compras.listarDocumentos().subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar la lista de documentos.');
        this.cargando.set(false);
      },
    });
  }
}
