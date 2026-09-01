import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { ErrorApi } from '../catalogo/producto.model';
import {
  Documento,
  Proveedor,
  nombreDeEstado,
  nombreDeTipo,
} from './compras.model';
import { ComprasService } from './compras.service';

/** US-14: la lista de proveedores y su historial de documentos. */
@Component({
  selector: 'app-proveedores',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './proveedores.component.html',
  styleUrl: './proveedores.component.scss',
})
export class ProveedoresComponent implements OnInit {
  private readonly compras = inject(ComprasService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);

  readonly esOperador = this.auth.esOperador;
  readonly lista = signal<Proveedor[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);
  readonly guardando = signal(false);

  readonly nombreDeEstado = nombreDeEstado;
  readonly nombreDeTipo = nombreDeTipo;

  /** Null = nadie en edición; '' = uno nuevo; un id = ese proveedor. */
  readonly editando = signal<string | null>(null);

  /** US-14: el historial desplegado, si lo hay. */
  readonly historialDe = signal<string | null>(null);
  readonly historial = signal<Documento[]>([]);

  readonly formulario = this.fb.nonNullable.group({
    razonSocial: ['', Validators.required],
    ruc: ['', [Validators.required, Validators.pattern(/^\d{11}$/)]],
    activo: [true],
  });

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando.set(true);
    this.compras.listarProveedores().subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar la lista de proveedores.');
        this.cargando.set(false);
      },
    });
  }

  nuevo(): void {
    this.editando.set(this.editando() === '' ? null : '');
    this.historialDe.set(null);
    this.limpiar();
    this.formulario.reset({ razonSocial: '', ruc: '', activo: true });
  }

  editar(proveedor: Proveedor): void {
    this.editando.set(this.editando() === proveedor.id ? null : proveedor.id);
    this.historialDe.set(null);
    this.limpiar();
    this.formulario.reset({
      razonSocial: proveedor.razonSocial,
      ruc: proveedor.ruc,
      activo: proveedor.activo,
    });
  }

  guardar(): void {
    if (this.formulario.invalid || this.guardando()) {
      this.formulario.markAllAsTouched();
      return;
    }

    const id = this.editando();
    const datos = this.formulario.getRawValue();
    this.guardando.set(true);
    this.limpiar();

    const peticion = id
      ? this.compras.actualizarProveedor(id, datos)
      : this.compras.crearProveedor(datos);

    peticion.subscribe({
      next: () => {
        this.editando.set(null);
        this.guardando.set(false);
        this.aviso.set(id ? 'Proveedor actualizado.' : 'Proveedor registrado.');
        this.cargar();
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  eliminar(proveedor: Proveedor): void {
    if (this.guardando()) {
      return;
    }
    this.guardando.set(true);
    this.limpiar();

    this.compras.eliminarProveedor(proveedor.id).subscribe({
      next: () => {
        this.guardando.set(false);
        this.aviso.set('Proveedor eliminado.');
        this.cargar();
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  /** US-14: el historial se pide al desplegarlo, no al cargar la lista. */
  alternarHistorial(proveedor: Proveedor): void {
    if (this.historialDe() === proveedor.id) {
      this.historialDe.set(null);
      return;
    }
    this.historialDe.set(proveedor.id);
    this.historial.set([]);
    this.compras.documentosDe(proveedor.id).subscribe({
      next: (documentos) => this.historial.set(documentos),
      error: () => this.error.set('No se pudo cargar el historial.'),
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
          ? 'Solo un operador puede modificar los proveedores.'
          : 'No se pudo guardar. Intenta de nuevo.'),
    );
  }
}
