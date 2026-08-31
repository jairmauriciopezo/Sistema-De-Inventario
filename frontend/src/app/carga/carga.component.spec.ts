import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { CargaComponent } from './carga.component';
import { VistaPreviaCarga } from './carga.model';
import { routes } from '../app.routes';

function evento(archivo: File | null): Event {
  return { target: { files: archivo ? [archivo] : [] } } as unknown as Event;
}

const xlsx = new File(['x'], 'catalogo.xlsx');
const zip = new File(['z'], 'fotos.zip');

const limpia: VistaPreviaCarga = {
  totalProductos: 2,
  totalSkus: 3,
  totalFilas: 3,
  errores: [],
  advertencias: [],
};

describe('CargaComponent', () => {
  let fixture: ComponentFixture<CargaComponent>;
  let componente: CargaComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [CargaComponent],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(CargaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('no revisa nada sin archivo', () => {
    componente.revisar();
    http.expectNone('/api/catalogo/carga/vista-previa');
  });

  it('manda el xlsx y el zip juntos al revisar', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.elegirImagenes(evento(zip));
    componente.revisar();

    const peticion = http.expectOne('/api/catalogo/carga/vista-previa');
    const cuerpo = peticion.request.body as FormData;
    expect(cuerpo.get('archivo')).toBe(xlsx);
    expect(cuerpo.get('imagenes')).toBe(zip);
    peticion.flush(limpia);

    expect(componente.previa()?.totalProductos).toBe(2);
  });

  it('sin zip no manda el campo de imágenes', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.revisar();

    const cuerpo = http.expectOne('/api/catalogo/carga/vista-previa').request.body as FormData;
    expect(cuerpo.has('imagenes')).toBeFalse();
    http.expectNone('/api/catalogo/carga');
  });

  it('un error bloqueante impide guardar', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.revisar();
    http.expectOne('/api/catalogo/carga/vista-previa').flush({
      ...limpia,
      errores: [{ filas: [2, 3], columna: 'sku', mensaje: "El SKU 'AVI' está repetido en el archivo." }],
    });

    expect(componente.puedeGuardar()).toBeFalse();

    componente.importar();
    http.expectNone('/api/catalogo/carga');
  });

  it('una advertencia no impide guardar', () => {
    // US-02: dos SKUs con el mismo UPC advierten, no bloquean.
    componente.elegirArchivo(evento(xlsx));
    componente.revisar();
    http.expectOne('/api/catalogo/carga/vista-previa').flush({
      ...limpia,
      advertencias: [{ filas: [2, 3], columna: 'upc', mensaje: 'El UPC se repite en 2 SKUs.' }],
    });

    expect(componente.puedeGuardar()).toBeTrue();

    componente.importar();
    http.expectOne('/api/catalogo/carga').flush({
      productosCreados: 2,
      skusCreados: 3,
      fotosAsociadas: 2,
    });

    expect(componente.resultado()?.skusCreados).toBe(3);
    expect(componente.resultado()?.fotosAsociadas).toBe(2);
    expect(componente.previa()).toBeNull();
  });

  it('cambiar el archivo invalida la vista previa anterior', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.revisar();
    http.expectOne('/api/catalogo/carga/vista-previa').flush(limpia);
    expect(componente.previa()).not.toBeNull();

    componente.elegirArchivo(evento(new File(['y'], 'otro.xlsx')));

    // Guardar con la previa del archivo anterior seria guardar a ciegas.
    expect(componente.previa()).toBeNull();
    expect(componente.puedeGuardar()).toBeFalse();
  });

  it('muestra el mensaje del backend cuando el archivo no se puede leer', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.revisar();
    http.expectOne('/api/catalogo/carga/vista-previa').flush(
      { mensaje: 'Al archivo le faltan columnas obligatorias: sku.', campos: [] },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toContain('columnas obligatorias');
    expect(componente.previa()).toBeNull();
  });

  it('traduce un 403 a un mensaje sobre el rol', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.revisar();
    http.expectOne('/api/catalogo/carga/vista-previa').flush(null, { status: 403, statusText: 'Forbidden' });

    expect(componente.error()).toContain('operador');
  });

  it('nombra las filas como se dicen en voz alta', () => {
    expect(componente.filas({ filas: [7], columna: 'sku', mensaje: '' })).toBe('Fila 7');
    expect(componente.filas({ filas: [2, 3], columna: 'sku', mensaje: '' })).toBe('Filas 2 y 3');
    expect(componente.filas({ filas: [2, 3, 7], columna: 'sku', mensaje: '' })).toBe('Filas 2, 3 y 7');
  });

  it('un problema de imagen se nombra por el ZIP, no por una fila', () => {
    // Un error de imagen no viene de ninguna fila del Excel; decir
    // «Fila undefined» seria peor que nombrar el archivo.
    expect(componente.filas({ filas: [], columna: 'P001.jpg', mensaje: '' })).toBe('En el ZIP');
  });

  it('un error de imagen tambien impide guardar', () => {
    componente.elegirArchivo(evento(xlsx));
    componente.elegirImagenes(evento(zip));
    componente.revisar();
    http.expectOne('/api/catalogo/carga/vista-previa').flush({
      ...limpia,
      errores: [{ filas: [], columna: 'P001.jpg', mensaje: "'P001.jpg' mide 800x800 y el mínimo es 1000x1000." }],
    });

    expect(componente.puedeGuardar()).toBeFalse();
  });
});
