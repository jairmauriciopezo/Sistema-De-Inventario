import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ErrorApi } from '../catalogo/producto.model';
import { ProblemaCarga, ResultadoCarga, VistaPreviaCarga } from './carga.model';
import { CargaService } from './carga.service';

/** US-01 y US-02: cargar el catálogo desde la plantilla. */
@Component({
  selector: 'app-carga',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './carga.component.html',
  styleUrl: './carga.component.scss',
})
export class CargaComponent {
  private readonly carga = inject(CargaService);
  private readonly router = inject(Router);

  readonly archivo = signal<File | null>(null);
  readonly imagenes = signal<File | null>(null);
  readonly previa = signal<VistaPreviaCarga | null>(null);
  readonly resultado = signal<ResultadoCarga | null>(null);
  readonly error = signal<string | null>(null);
  readonly trabajando = signal(false);

  readonly urlPlantilla = this.carga.urlPlantilla();

  /** US-01: un solo error bloqueante impide guardar cualquier fila. */
  readonly puedeGuardar = computed(() => {
    const previa = this.previa();
    return previa !== null && previa.errores.length === 0;
  });

  elegirArchivo(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    this.archivo.set(entrada.files?.[0] ?? null);
    this.reiniciar();
  }

  elegirImagenes(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    this.imagenes.set(entrada.files?.[0] ?? null);
    this.reiniciar();
  }

  /** Cambiar un archivo invalida la vista previa anterior. */
  private reiniciar(): void {
    this.previa.set(null);
    this.resultado.set(null);
    this.error.set(null);
  }

  revisar(): void {
    const archivo = this.archivo();
    if (!archivo || this.trabajando()) {
      return;
    }

    this.trabajando.set(true);
    this.error.set(null);

    this.carga.vistaPrevia(archivo, this.imagenes()).subscribe({
      next: (previa) => {
        this.previa.set(previa);
        this.trabajando.set(false);
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  importar(): void {
    const archivo = this.archivo();
    if (!archivo || !this.puedeGuardar() || this.trabajando()) {
      return;
    }

    this.trabajando.set(true);
    this.error.set(null);

    this.carga.importar(archivo, this.imagenes()).subscribe({
      next: (resultado) => {
        this.resultado.set(resultado);
        this.previa.set(null);
        this.trabajando.set(false);
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  verCatalogo(): void {
    this.router.navigate(['/catalogo']);
  }

  /**
   * «Fila 7», «Filas 2 y 3»: como se dice en voz alta. Un problema de imagen no
   * viene de ninguna fila del Excel, así que se nombra por el ZIP.
   */
  filas(problema: ProblemaCarga): string {
    const numeros = problema.filas;
    if (numeros.length === 0) {
      return 'En el ZIP';
    }
    if (numeros.length === 1) {
      return `Fila ${numeros[0]}`;
    }
    const ultimas = numeros.slice(0, -1).join(', ');
    return `Filas ${ultimas} y ${numeros[numeros.length - 1]}`;
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.trabajando.set(false);
    this.previa.set(null);

    const cuerpo = fallo.error as ErrorApi | null;
    if (cuerpo?.mensaje) {
      this.error.set(cuerpo.mensaje);
      return;
    }
    this.error.set(
      fallo.status === 403
        ? 'Solo un operador puede cargar el catálogo.'
        : 'No se pudo procesar el archivo. Intenta de nuevo.',
    );
  }
}
