import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ProductoFormComponent } from './producto-form.component';
import { routes } from '../app.routes';

function configurar(id: string | null) {
  return TestBed.configureTestingModule({
    imports: [ProductoFormComponent],
    providers: [
      provideRouter(routes),
      provideHttpClient(),
      provideHttpClientTesting(),
      {
        provide: ActivatedRoute,
        // paramMap as an observable, matching what the component listens to so
        // that a create-then-view navigation reloads the form.
        useValue: { paramMap: of(convertToParamMap(id ? { id } : {})) },
      },
    ],
  }).compileComponents();
}

describe('ProductoFormComponent (crear)', () => {
  let fixture: ComponentFixture<ProductoFormComponent>;
  let componente: ProductoFormComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await configurar(null);
    fixture = TestBed.createComponent(ProductoFormComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('arranca con una sola fila y sin variantes', () => {
    expect(componente.filas.length).toBe(1);
    expect(componente.conVariantes()).toBeFalse();
  });

  it('no envía nada si falta el nombre o el SKU', () => {
    componente.guardar();
    http.expectNone('/api/productos');
  });

  it('envía un producto sin variantes con un solo SKU de variante nula', () => {
    componente.formulario.patchValue({ codigo: 'P001', nombre: 'Aviator', marca: 'RayBan' });
    componente.filas.at(0).patchValue({ sku: 'ARM-AVI', upc: '7501234567890' });

    componente.guardar();

    const peticion = http.expectOne('/api/productos');
    expect(peticion.request.body.skus.length).toBe(1);
    expect(peticion.request.body.skus[0].varianteValor).toBeNull();
    peticion.flush({ id: 'p1', codigo: 'P001', nombre: 'Aviator', marca: null, activo: true, skus: [] });
  });

  it('al apagar las variantes deja una sola fila y limpia sus valores', () => {
    componente.alternarVariantes();
    componente.agregarFila();
    componente.filas.at(0).patchValue({ varianteNombre: 'color', varianteValor: 'negro' });
    expect(componente.filas.length).toBe(2);

    componente.alternarVariantes();

    // Mandar una mezcla de filas con y sin variante lo rechazaría el backend.
    expect(componente.filas.length).toBe(1);
    expect(componente.filas.at(0).getRawValue().varianteValor).toBe('');
  });

  it('muestra el mensaje del backend tal cual en un conflicto', () => {
    componente.formulario.patchValue({ codigo: 'P001', nombre: 'Aviator' });
    componente.filas.at(0).patchValue({ sku: 'ARM-REPE' });
    componente.guardar();

    http.expectOne('/api/productos').flush(
      { mensaje: "Ya existe el SKU 'ARM-REPE' en otro producto.", campos: [] },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toBe("Ya existe el SKU 'ARM-REPE' en otro producto.");
    expect(componente.guardando()).toBeFalse();
  });

  it('traduce un 403 a un mensaje sobre el rol', () => {
    componente.formulario.patchValue({ codigo: 'P001', nombre: 'Aviator' });
    componente.filas.at(0).patchValue({ sku: 'X-1' });
    componente.guardar();

    http.expectOne('/api/productos').flush(null, { status: 403, statusText: 'Forbidden' });

    expect(componente.error()).toContain('operador');
  });
});

describe('ProductoFormComponent (editar)', () => {
  let fixture: ComponentFixture<ProductoFormComponent>;
  let componente: ProductoFormComponent;
  let http: HttpTestingController;

  const existente = {
    id: 'p1',
    codigo: 'P001',
    nombre: 'Aviator',
    marca: 'RayBan',
    activo: true,
    skus: [
      { id: 's1', sku: 'A-NEG', upc: '750', varianteNombre: 'color', varianteValor: 'negro', activo: true },
    ],
  };

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await configurar('p1');
    fixture = TestBed.createComponent(ProductoFormComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/productos/p1').flush(existente);
  });

  afterEach(() => http.verify());

  it('carga el producto y bloquea el código', () => {
    expect(componente.editando()).toBeTrue();
    // El codigo agrupa las filas del archivo de carga de US-01.
    expect(componente.formulario.controls.codigo.disabled).toBeTrue();
    expect(componente.conVariantes()).toBeTrue();
  });

  it('guarda nombre, marca y estado sin mandar el código', () => {
    componente.formulario.patchValue({ nombre: 'Wayfarer', marca: 'Oakley', activo: false });
    componente.guardar();

    const peticion = http.expectOne('/api/productos/p1');
    expect(peticion.request.method).toBe('PUT');
    expect(peticion.request.body).toEqual({ nombre: 'Wayfarer', marca: 'Oakley', activo: false });
    peticion.flush({ ...existente, nombre: 'Wayfarer', activo: false });

    expect(componente.aviso()).toContain('guardados');
  });

  it('agrega una variante y recarga la ficha', () => {
    componente.filaNueva.patchValue({ sku: 'A-ROJ', varianteNombre: 'color', varianteValor: 'rojo' });
    componente.agregarVariante();

    const alta = http.expectOne('/api/productos/p1/skus');
    expect(alta.request.method).toBe('POST');
    alta.flush({ id: 's2', sku: 'A-ROJ', upc: null, varianteNombre: 'color', varianteValor: 'rojo', activo: true });

    http.expectOne('/api/productos/p1').flush(existente);
    expect(componente.aviso()).toContain('Variante agregada');
  });

  it('un producto con movimientos no se elimina y lo explica', () => {
    componente.eliminar();

    http.expectOne('/api/productos/p1').flush(
      { mensaje: 'Este producto ya tiene movimientos registrados. Desactivalo en lugar de eliminarlo.', campos: [] },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toContain('Desactivalo');
  });
});
