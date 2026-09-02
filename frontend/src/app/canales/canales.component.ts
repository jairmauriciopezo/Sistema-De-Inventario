import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import { Canal, Publicacion, ResultadoImportacion } from './canales.model';
import { CanalesService } from './canales.service';

/**
 * US-20 (topes y reserva) y US-23 (códigos externos).
 *
 * <p>Nada de acá envía nada a ninguna plataforma: de eso se encarga la cola de
 * US-21. Lo que se configura es con qué números se calcula lo que se envía.
 */
@Component({
  selector: 'app-canales',
  standalone: true,
  imports: [ReactiveFormsModule],
  templateUrl: './canales.component.html',
  styleUrl: './canales.component.scss',
})
export class CanalesComponent implements OnInit {
  private readonly canales = inject(CanalesService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);

  readonly esOperador = this.auth.esOperador;
  readonly lista = signal<Canal[]>([]);
  readonly cargando = signal(true);
  readonly guardando = signal(false);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);

  /** Qué canal se está configurando. */
  readonly editando = signal<string | null>(null);
  readonly formulario = this.fb.nonNullable.group({
    topePorDefecto: [null as number | null],
    comisionPorcentaje: [
      0,
      [Validators.required, Validators.min(0), Validators.max(100)],
    ],
    activo: [false],
  });

  /** Qué canal tiene desplegadas sus publicaciones. */
  readonly viendo = signal<string | null>(null);
  readonly publicaciones = signal<Publicacion[]>([]);
  readonly soloSinCodigo = signal(false);

  /** US-23: el resultado del último cruce, y en qué canal se hizo. */
  readonly importacion = signal<ResultadoImportacion | null>(null);
  readonly importadoEn = signal<string | null>(null);
  readonly importando = signal(false);

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando.set(true);
    this.canales.listar().subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudieron cargar los canales.');
        this.cargando.set(false);
      },
    });
  }

  // --- US-20: configurar el canal ---

  editar(canal: Canal): void {
    this.editando.set(this.editando() === canal.id ? null : canal.id);
    this.viendo.set(null);
    this.limpiar();
    this.formulario.reset({
      topePorDefecto: canal.topePorDefecto,
      comisionPorcentaje: canal.comisionPorcentaje,
      activo: canal.activo,
    });
  }

  guardarCanal(canal: Canal): void {
    if (this.formulario.invalid || this.guardando()) {
      this.formulario.markAllAsTouched();
      this.error.set('Revisa el tope y la comisión.');
      return;
    }

    this.guardando.set(true);
    this.limpiar();

    const datos = this.formulario.getRawValue();
    this.canales
      .guardarCanal(canal.id, {
        // Vacío es «sin tope»: se ofrece todo lo disponible, que no es cero.
        topePorDefecto:
          datos.topePorDefecto === null ? null : Number(datos.topePorDefecto),
        comisionPorcentaje: Number(datos.comisionPorcentaje),
        activo: datos.activo,
      })
      .subscribe({
        next: () => {
          this.guardando.set(false);
          this.editando.set(null);
          this.aviso.set(`${canal.nombre} actualizado.`);
          this.cargar();
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  // --- US-20 y US-23: las publicaciones del canal ---

  verPublicaciones(canal: Canal): void {
    if (this.viendo() === canal.id) {
      this.viendo.set(null);
      return;
    }
    this.viendo.set(canal.id);
    this.editando.set(null);
    this.limpiar();
    this.cargarPublicaciones(canal.id);
  }

  alternarSinCodigo(canalId: string): void {
    this.soloSinCodigo.set(!this.soloSinCodigo());
    this.cargarPublicaciones(canalId);
  }

  private cargarPublicaciones(canalId: string): void {
    this.publicaciones.set([]);
    this.canales.publicacionesDeCanal(canalId, this.soloSinCodigo()).subscribe({
      next: (lista) => this.publicaciones.set(lista),
      error: () => this.error.set('No se pudieron cargar las publicaciones.'),
    });
  }

  // --- US-23: importar el cruce por UPC ---

  importar(evento: Event, canal: Canal): void {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    if (!archivo) {
      return;
    }

    this.importando.set(true);
    this.limpiar();
    this.importacion.set(null);
    this.importadoEn.set(null);

    this.canales.importar(canal.id, archivo).subscribe({
      next: (resultado) => {
        this.importando.set(false);
        this.importacion.set(resultado);
        this.aviso.set(
          `${resultado.asignados} código(s) asignados en ${canal.nombre}.`,
        );
        // El resultado se muestra dentro de este canal, no al final de la
        // página: ahí había que buscarlo pasando los otros dos.
        this.importadoEn.set(canal.id);
        this.cargar();
        this.cargarPublicaciones(canal.id);
        entrada.value = '';
      },
      error: (fallo) => {
        this.importando.set(false);
        this.mostrarFallo(fallo);
        entrada.value = '';
      },
    });
  }

  private limpiar(): void {
    this.error.set(null);
    this.aviso.set(null);
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.guardando.set(false);
    const cuerpo = fallo.error as ErrorApi | null;
    if (cuerpo?.campos?.length) {
      this.error.set(cuerpo.campos.map((c) => c.mensaje).join(' '));
      return;
    }
    this.error.set(
      cuerpo?.mensaje ??
        (fallo.status === 403
          ? 'Solo un operador puede configurar los canales.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }
}
