import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import { Envio, ResumenDeEnvios } from './envios.model';
import { EnviosService } from './envios.service';

/**
 * US-22: la cola hacia las plataformas, vista por una persona.
 *
 * <p>Mirarla la pueden los dos roles: saber qué está desincronizado no es
 * escribir. Forzar un reenvío sí toca las plataformas, así que es del operador.
 */
@Component({
  selector: 'app-envios',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './envios.component.html',
  styleUrl: './envios.component.scss',
})
export class EnviosComponent implements OnInit {
  private readonly envios = inject(EnviosService);
  private readonly auth = inject(AuthService);

  readonly esOperador = this.auth.esOperador;
  readonly resumen = signal<ResumenDeEnvios | null>(null);
  readonly cargando = signal(true);
  readonly forzando = signal(false);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando.set(true);
    this.envios.resumen().subscribe({
      next: (resumen) => {
        this.resumen.set(resumen);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar la cola.');
        this.cargando.set(false);
      },
    });
  }

  reenviarTodo(): void {
    if (this.forzando()) {
      return;
    }
    this.forzando.set(true);
    this.limpiar();
    this.envios.reenviarTodo().subscribe({
      next: (resultado) => {
        this.forzando.set(false);
        this.aviso.set(resultado.mensaje);
        this.cargar();
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  reenviarSku(envio: Envio): void {
    if (this.forzando()) {
      return;
    }
    this.forzando.set(true);
    this.limpiar();
    this.envios.reenviarSku(envio.skuId).subscribe({
      next: (resultado) => {
        this.forzando.set(false);
        this.aviso.set(`${envio.sku}: ${resultado.mensaje}`);
        this.cargar();
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  /** Cuántos intentos le quedan a un mensaje antes de rendirse. */
  intentosRestantes(envio: Envio): number {
    return Math.max(0, envio.intentosMaximos - envio.intentos);
  }

  /**
   * Un mensaje que todavía no falló nunca no tiene por qué mostrar "0 de 5":
   * el reintento solo importa cuando ya hubo un tropiezo.
   */
  tuvoTropiezos(envio: Envio): boolean {
    return envio.intentos > 0;
  }

  private limpiar(): void {
    this.error.set(null);
    this.aviso.set(null);
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.forzando.set(false);
    const cuerpo = fallo.error as ErrorApi | null;
    this.error.set(
      cuerpo?.mensaje ??
        (fallo.status === 403
          ? 'Solo un operador puede forzar un reenvío.'
          : 'No se pudo forzar el reenvío. Intenta de nuevo.'),
    );
  }
}
