import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Validators } from '@angular/forms';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ProductoFichaComponent } from './producto-ficha.component';
import { Movimiento, ProductoDetalle } from './producto.model';
import { routes } from '../app.routes';

const sku = {
  id: 's1',
  sku: 'ARM-AVI-NEG',
  upc: '7501234567890',
  varianteNombre: 'color',
  varianteValor: 'negro',
  activo: true,
  stock: 0,
  costoPromedio: null,
  contado: false,
  canales: [],
};

const detalle: ProductoDetalle = {
  id: 'p1',
  codigo: 'P001',
  nombre: 'Armazón Aviator',
  marca: 'RayBan',
  activo: true,
  fotoUrl: null,
  stockTotal: 0,
  skus: [sku],
};

function movimiento(parcial: Partial<Movimiento>): Movimiento {
  return {
    id: 'm1',
    tipo: 'INVENTARIO_INICIAL',
    cantidad: 12,
    ocurridoEn: '2026-08-01T12:00:00Z',
    canalOrigen: 'INTERNO',
    motivo: null,
    referencia: null,
    costoUnitario: null,
    costoPromedioResultante: null,
    usuario: 'Mauricio Pezo',
    saldoResultante: 12,
    anulado: false,
    anulaA: null,
    ...parcial,
  };
}

/** US-09 (inventario inicial) y US-07 (anulación) desde la ficha. */
describe('ProductoFichaComponent · movimientos', () => {
  let fixture: ComponentFixture<ProductoFichaComponent>;
  let componente: ProductoFichaComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [ProductoFichaComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: 'p1' })) } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProductoFichaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  afterEach(() => http.verify());

  // --- US-09 --------------------------------------------------------------

  it('registra el inventario inicial con la cantidad tecleada', () => {
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: 12, costoUnitario: 100, ocurridoEn: '' });
    componente.registrarConteo(sku);

    const peticion = http.expectOne('/api/skus/s1/inventario-inicial');
    expect(peticion.request.method).toBe('POST');
    // US-10: el costo viaja con lo que entra.
    expect(peticion.request.body).toEqual({ cantidad: 12, costoUnitario: 100, ocurridoEn: null });
    peticion.flush(movimiento({}));

    // El stock y el historial cambiaron los dos: se recarga la ficha.
    http.expectOne('/api/productos/p1/detalle').flush({ ...detalle, stockTotal: 12 });
    expect(componente.aviso()).toContain('registrado');
  });

  it('una fecha elegida viaja con el conteo', () => {
    // El estante se contó el martes aunque se tipee el viernes.
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: 5, costoUnitario: 100, ocurridoEn: '2026-08-25' });
    componente.registrarConteo(sku);

    const peticion = http.expectOne('/api/skus/s1/inventario-inicial');
    expect(peticion.request.body.ocurridoEn).toBe('2026-08-25T12:00:00Z');
    peticion.flush(movimiento({}));
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  it('cero es una cantidad válida', () => {
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: 0, costoUnitario: null, ocurridoEn: '' });
    componente.registrarConteo(sku);

    http.expectOne('/api/skus/s1/inventario-inicial').flush(movimiento({ cantidad: 0 }));
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  it('una cantidad negativa no se envía', () => {
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: -3, costoUnitario: null, ocurridoEn: '' });
    componente.registrarConteo(sku);

    http.expectNone('/api/skus/s1/inventario-inicial');
  });

  it('muestra el mensaje del backend si el SKU ya fue contado', () => {
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: 12, costoUnitario: 100, ocurridoEn: '' });
    componente.registrarConteo(sku);

    http.expectOne('/api/skus/s1/inventario-inicial').flush(
      { mensaje: 'Este SKU ya tiene su inventario inicial. Si estaba equivocado, anúlalo y regístralo de nuevo.', campos: [] },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toContain('anúlalo');
  });

  // --- US-08 --------------------------------------------------------------

  it('manda lo contado, nunca la diferencia', () => {
    const conStock = { ...sku, stock: 12 };
    componente.abrirAjuste(conStock);
    componente.ajuste.setValue({ cantidadContada: 9, motivo: 'Faltaban tres', costoUnitario: null });
    componente.registrarAjuste(conStock);

    const peticion = http.expectOne('/api/skus/s1/ajuste-conteo');
    // La diferencia la calcula el backend contra el stock del momento.
    // Falta mercadería: sale al promedio vigente y no se pregunta el costo.
    expect(peticion.request.body).toEqual({
      cantidadContada: 9,
      motivo: 'Faltaban tres',
      costoUnitario: null,
    });
    peticion.flush({
      stockAnterior: 12,
      cantidadContada: 9,
      diferencia: -3,
      stockResultante: 9,
      movimiento: movimiento({ tipo: 'AJUSTE_CONTEO', cantidad: -3 }),
    });

    http.expectOne('/api/productos/p1/detalle').flush(detalle);
    expect(componente.aviso()).toContain('-3');
  });

  it('sin diferencia lo dice en vez de fingir que pasó algo', () => {
    const conStock = { ...sku, stock: 12 };
    componente.abrirAjuste(conStock);
    componente.ajuste.setValue({ cantidadContada: 12, motivo: 'Conteo semanal', costoUnitario: null });
    componente.registrarAjuste(conStock);

    http.expectOne('/api/skus/s1/ajuste-conteo').flush({
      stockAnterior: 12,
      cantidadContada: 12,
      diferencia: 0,
      stockResultante: 12,
      movimiento: null,
    });
    http.expectOne('/api/productos/p1/detalle').flush(detalle);

    expect(componente.aviso()).toContain('No se generó ningún movimiento');
  });

  it('la vista previa de la diferencia es solo para quien escribe', () => {
    const conStock = { ...sku, stock: 12 };
    componente.abrirAjuste(conStock);

    // Al abrirlo se parte del stock actual: la diferencia arranca en cero.
    expect(componente.diferenciaPrevista(conStock)).toBe(0);

    componente.ajuste.patchValue({ cantidadContada: 9 });
    expect(componente.diferenciaPrevista(conStock)).toBe(-3);

    componente.ajuste.patchValue({ cantidadContada: 15 });
    expect(componente.diferenciaPrevista(conStock)).toBe(3);
  });

  it('sin motivo el ajuste no se envía', () => {
    componente.abrirAjuste(sku);
    componente.ajuste.setValue({ cantidadContada: 9, motivo: '', costoUnitario: null });
    componente.registrarAjuste(sku);

    http.expectNone('/api/skus/s1/ajuste-conteo');
  });

  it('abrir el ajuste cierra el conteo inicial', () => {
    // Dos formularios abiertos sobre el mismo SKU se pisarían.
    componente.abrirConteo(sku);
    expect(componente.contando()).toBe('s1');

    componente.abrirAjuste(sku);
    expect(componente.contando()).toBeNull();
    expect(componente.ajustando()).toBe('s1');
  });

  // --- US-07 --------------------------------------------------------------

  it('solo deja anular lo que no está anulado y no es una anulación', () => {
    expect(componente.puedeAnular(movimiento({}))).toBeTrue();
    expect(componente.puedeAnular(movimiento({ anulado: true }))).toBeFalse();
    // Una anulación no se anula: la corrección es registrar de nuevo.
    expect(componente.puedeAnular(movimiento({ anulaA: 'm1' }))).toBeFalse();
  });

  it('anular manda el motivo y recarga', () => {
    const original = movimiento({});
    componente.abrirAnulacion(original);
    componente.anulacion.setValue({ motivo: 'Conté el estante equivocado' });
    componente.confirmarAnulacion(original, sku);

    const peticion = http.expectOne('/api/movimientos/m1/anular');
    expect(peticion.request.body).toEqual({ motivo: 'Conté el estante equivocado' });
    peticion.flush(movimiento({ id: 'm2', cantidad: -12, anulaA: 'm1' }));

    http.expectOne('/api/productos/p1/detalle').flush(detalle);
    expect(componente.aviso()).toContain('sigue en el historial');
  });

  it('sin motivo no se envía nada', () => {
    const original = movimiento({});
    componente.abrirAnulacion(original);
    componente.anulacion.setValue({ motivo: '' });
    componente.confirmarAnulacion(original, sku);

    http.expectNone('/api/movimientos/m1/anular');
    expect(componente.anulacion.touched).toBeTrue();
  });

  it('si el historial está abierto también se recarga', () => {
    componente.alternarHistorial(sku);
    http.expectOne('/api/skus/s1/movimientos').flush([movimiento({})]);

    const original = movimiento({});
    componente.abrirAnulacion(original);
    componente.anulacion.setValue({ motivo: 'Error' });
    componente.confirmarAnulacion(original, sku);

    http.expectOne('/api/movimientos/m1/anular').flush(movimiento({ id: 'm2' }));
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
    // El historial estaba a la vista: se refresca sin que haya que cerrarlo.
    http.expectOne('/api/skus/s1/movimientos').flush([
      movimiento({ anulado: true }),
      movimiento({ id: 'm2', cantidad: -12, anulaA: 'm1' }),
    ]);

    expect(componente.historial().length).toBe(2);
  });

  // --- US-10: el costo al contar -------------------------------------------

  it('no manda el conteo sin costo cuando entra mercadería', () => {
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: 12, costoUnitario: null, ocurridoEn: '' });

    componente.registrarConteo(sku);

    // Sin esto el backend responde 409 y el operador pierde lo que contó.
    http.expectNone('/api/skus/s1/inventario-inicial');
    expect(componente.error()).toContain('costo unitario');
  });

  it('un estante contado vacío no pide costo', () => {
    componente.abrirConteo(sku);
    componente.conteo.setValue({ cantidad: 0, costoUnitario: null, ocurridoEn: '' });

    componente.registrarConteo(sku);

    const peticion = http.expectOne('/api/skus/s1/inventario-inicial');
    expect(peticion.request.body.costoUnitario).toBeNull();
    peticion.flush(movimiento({ cantidad: 0 }));
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  it('el ajuste pide costo solo si el conteo encuentra de más', () => {
    const conStock = { ...sku, stock: 12 };
    componente.abrirAjuste(conStock);
    componente.ajuste.setValue({ cantidadContada: 15, motivo: 'Aparecieron tres', costoUnitario: null });

    componente.registrarAjuste(conStock);

    http.expectNone('/api/skus/s1/ajuste-conteo');
    expect(componente.error()).toContain('costo unitario');

    // Con el costo puesto sí sale.
    componente.ajuste.patchValue({ costoUnitario: 45.5 });
    componente.registrarAjuste(conStock);

    const peticion = http.expectOne('/api/skus/s1/ajuste-conteo');
    expect(peticion.request.body.costoUnitario).toBe(45.5);
    peticion.flush({
      stockAnterior: 12,
      cantidadContada: 15,
      diferencia: 3,
      stockResultante: 15,
      movimiento: movimiento({ cantidad: 3 }),
    });
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  // --- US-15: salida manual con motivo -------------------------------------

  it('registra una salida con su motivo y descuenta el stock', () => {
    const conStock = { ...sku, stock: 10 };
    componente.abrirSalida(conStock);
    componente.salida.setValue({
      tipo: 'SALIDA_MERMA',
      cantidad: 3,
      nota: 'Armazón quebrado',
    });

    componente.registrarSalida(conStock);

    const peticion = http.expectOne('/api/skus/s1/salida');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual({
      tipo: 'SALIDA_MERMA',
      cantidad: 3,
      nota: 'Armazón quebrado',
    });
    peticion.flush({
      movimiento: movimiento({ tipo: 'SALIDA_MERMA', cantidad: -3 }),
      stockResultante: 7,
      publicacion: [],
    });

    http.expectOne('/api/productos/p1/detalle').flush(detalle);
    expect(componente.aviso()).toContain('Quedan 7');
  });

  it('una nota vacía viaja como null, no como cadena vacía', () => {
    const conStock = { ...sku, stock: 10 };
    componente.abrirSalida(conStock);
    componente.salida.setValue({ tipo: 'SALIDA_USO_INTERNO', cantidad: 1, nota: '   ' });

    componente.registrarSalida(conStock);

    const peticion = http.expectOne('/api/skus/s1/salida');
    expect(peticion.request.body.nota).toBeNull();
    peticion.flush({
      movimiento: movimiento({ tipo: 'SALIDA_USO_INTERNO', cantidad: -1 }),
      stockResultante: 9,
      publicacion: [],
    });
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  it('pedir más de lo que hay lo dice en pantalla y no manda nada', () => {
    // El [max] del input agrega un validador de Angular: sin traducirlo a un
    // mensaje, el operador clickeaba y no pasaba absolutamente nada.
    const conStock = { ...sku, stock: 2 };
    componente.abrirSalida(conStock);
    componente.salida.setValue({ tipo: 'SALIDA_MERMA', cantidad: 5, nota: '' });
    componente.salida.controls.cantidad.setValidators([Validators.max(conStock.stock)]);
    componente.salida.controls.cantidad.updateValueAndValidity();

    componente.registrarSalida(conStock);

    http.expectNone('/api/skus/s1/salida');
    expect(componente.error()).toContain('quedan 2');
  });

  it('el préstamo se ofrece pero no está disponible desde acá', () => {
    // US-17 lo abre con su tercero; una SALIDA_PRESTAMO suelta sería un
    // préstamo que nadie puede cobrar ni cerrar.
    const prestamo = componente.motivos.find((m) => m.tipo === 'SALIDA_PRESTAMO');
    expect(prestamo).toBeDefined();
    expect(prestamo!.disponible).toBeFalse();
    expect(componente.motivos.filter((m) => m.disponible).length).toBe(3);
  });
});
