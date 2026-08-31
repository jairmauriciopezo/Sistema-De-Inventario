import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { CrearSku, ErrorApi, Producto } from './producto.model';
import { ProductoService } from './producto.service';

@Component({
  selector: 'app-producto-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './producto-form.component.html',
  styleUrl: './producto-form.component.scss',
})
export class ProductoFormComponent implements OnInit {
  private readonly productos = inject(ProductoService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  readonly esOperador = this.auth.esOperador;
  readonly existente = signal<Producto | null>(null);
  readonly editando = computed(() => this.existente() !== null);

  readonly guardando = signal(false);
  readonly error = signal<string | null>(null);
  readonly aviso = signal<string | null>(null);
  readonly conVariantes = signal(false);

  readonly formulario = this.fb.nonNullable.group({
    codigo: ['', Validators.required],
    nombre: ['', Validators.required],
    marca: [''],
    activo: [true],
  });

  /** Only used while creating; an existing producto adds variants one at a time. */
  readonly filas = this.fb.array<ReturnType<ProductoFormComponent['nuevaFila']>>([]);

  readonly filaNueva = this.fb.nonNullable.group({
    sku: ['', Validators.required],
    upc: [''],
    varianteNombre: [''],
    varianteValor: [''],
  });

  private nuevaFila() {
    return this.fb.nonNullable.group({
      sku: ['', Validators.required],
      upc: [''],
      varianteNombre: [''],
      varianteValor: [''],
    });
  }

  ngOnInit(): void {
    // Reacts to the parameter instead of reading the snapshot once: creating a
    // producto navigates from /catalogo/nuevo to /catalogo/:id, and Angular
    // reuses this same component instance, so ngOnInit does not run again. With
    // a snapshot the freshly created producto would land on its own page and
    // find it empty.
    this.ruta.paramMap.subscribe((parametros) => {
      const id = parametros.get('id');

      if (!id) {
        this.existente.set(null);
        this.formulario.controls.codigo.enable();
        this.filas.clear();
        this.filas.push(this.nuevaFila());
        return;
      }

      this.productos.ver(id).subscribe({
        next: (producto) => this.cargar(producto),
        error: () => this.error.set('No se pudo cargar el producto.'),
      });
    });
  }

  private cargar(producto: Producto): void {
    this.existente.set(producto);
    this.formulario.patchValue({
      codigo: producto.codigo,
      nombre: producto.nombre,
      marca: producto.marca ?? '',
      activo: producto.activo,
    });
    // The codigo is what US-01 groups the import file by; changing it would
    // break that correspondence silently, so it is shown but never edited.
    this.formulario.controls.codigo.disable();
    this.conVariantes.set(producto.skus.some((s) => s.varianteValor !== null));
  }

  get filasArray(): FormArray {
    return this.filas as unknown as FormArray;
  }

  agregarFila(): void {
    this.filas.push(this.nuevaFila());
  }

  quitarFila(indice: number): void {
    if (this.filas.length > 1) {
      this.filas.removeAt(indice);
    }
  }

  alternarVariantes(): void {
    const activar = !this.conVariantes();
    this.conVariantes.set(activar);
    if (!activar) {
      // Without variants a producto has exactly one SKU: drop the extra rows
      // instead of sending a mix the backend would reject.
      while (this.filas.length > 1) {
        this.filas.removeAt(1);
      }
      this.filas.at(0).patchValue({ varianteNombre: '', varianteValor: '' });
    }
  }

  guardar(): void {
    if (this.guardando()) {
      return;
    }
    this.error.set(null);
    this.aviso.set(null);

    if (this.editando()) {
      this.guardarCambios();
    } else {
      this.crear();
    }
  }

  private crear(): void {
    if (this.formulario.invalid || this.filas.invalid) {
      this.formulario.markAllAsTouched();
      this.filas.markAllAsTouched();
      return;
    }

    const datos = this.formulario.getRawValue();
    this.guardando.set(true);

    this.productos
      .crear({
        codigo: datos.codigo,
        nombre: datos.nombre,
        marca: datos.marca || null,
        skus: this.filas.controls.map((fila) => this.comoSku(fila.getRawValue())),
      })
      .subscribe({
        next: (producto) => this.router.navigate(['/catalogo', producto.id]),
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  private guardarCambios(): void {
    const producto = this.existente();
    if (!producto || this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }

    const datos = this.formulario.getRawValue();
    this.guardando.set(true);

    this.productos
      .actualizar(producto.id, {
        nombre: datos.nombre,
        marca: datos.marca || null,
        activo: datos.activo,
      })
      .subscribe({
        next: (actualizado) => {
          this.existente.set(actualizado);
          this.guardando.set(false);
          this.aviso.set('Cambios guardados.');
        },
        error: (fallo) => this.mostrarFallo(fallo),
      });
  }

  agregarVariante(): void {
    const producto = this.existente();
    if (!producto || this.filaNueva.invalid || this.guardando()) {
      this.filaNueva.markAllAsTouched();
      return;
    }

    this.error.set(null);
    this.aviso.set(null);
    this.guardando.set(true);

    this.productos.agregarSku(producto.id, this.comoSku(this.filaNueva.getRawValue())).subscribe({
      next: () => {
        this.filaNueva.reset({ sku: '', upc: '', varianteNombre: '', varianteValor: '' });
        this.guardando.set(false);
        this.aviso.set('Variante agregada.');
        this.productos.ver(producto.id).subscribe((fresco) => this.existente.set(fresco));
      },
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  eliminar(): void {
    const producto = this.existente();
    if (!producto || this.guardando()) {
      return;
    }

    this.error.set(null);
    this.guardando.set(true);

    this.productos.eliminar(producto.id).subscribe({
      next: () => this.router.navigate(['/catalogo']),
      error: (fallo) => this.mostrarFallo(fallo),
    });
  }

  private comoSku(fila: {
    sku: string;
    upc: string;
    varianteNombre: string;
    varianteValor: string;
  }): CrearSku {
    return {
      sku: fila.sku,
      upc: fila.upc || null,
      varianteNombre: fila.varianteNombre || null,
      varianteValor: fila.varianteValor || null,
    };
  }

  private mostrarFallo(fallo: HttpErrorResponse): void {
    this.guardando.set(false);

    const cuerpo = fallo.error as ErrorApi | null;
    if (cuerpo?.campos?.length) {
      this.error.set(cuerpo.campos.map((c) => c.mensaje).join(' '));
      return;
    }
    if (cuerpo?.mensaje) {
      // The backend writes these for the person reading them, not for a log.
      this.error.set(cuerpo.mensaje);
      return;
    }
    this.error.set(
      fallo.status === 403
        ? 'Solo un operador puede modificar el catálogo.'
        : 'No se pudo guardar. Intenta de nuevo.',
    );
  }
}
