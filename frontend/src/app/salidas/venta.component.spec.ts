import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import {
  ComponentFixture,
  TestBed,
  fakeAsync,
  tick,
} from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { SkuVenta } from './salidas.model';
import { VentaComponent } from './venta.component';
import { routes } from '../app.routes';

const UPC = '7501234567890';

function venta(parcial: Partial<SkuVenta> = {}): SkuVenta {
  return {
    id: 's1',
    sku: 'ARM-AVI-NEG',
    upc: UPC,
    producto: 'Armazón Aviator',
    marca: 'RayBan',
    variante: 'color: negro',
    fotoUrl: '/api/archivos/p001-400.jpg',
    stock: 10,
    ...parcial,
  };
}

describe('VentaComponent (US-16)', () => {
  let fixture: ComponentFixture<VentaComponent>;
  let componente: VentaComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [VentaComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(VentaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('un código escaneado con un solo SKU se elige solo: escanear y confirmar', () => {
    componente.busqueda.setValue(UPC, { emitEvent: false });
    componente.alEnviar();

    const peticion = http.expectOne((p) => p.url === '/api/skus/por-upc');
    expect(peticion.request.params.get('upc')).toBe(UPC);
    peticion.flush([venta()]);

    // Sin pasar por una lista de opciones: son dos acciones en total.
    expect(componente.elegido()?.sku).toBe('ARM-AVI-NEG');
    expect(componente.opcionesDelEscaneo()).toEqual([]);
    expect(componente.cantidad.value).toBe(1);
  });

  it('un código compartido entre variantes exige elegir', () => {
    componente.busqueda.setValue(UPC, { emitEvent: false });
    componente.alEnviar();

    http
      .expectOne((p) => p.url === '/api/skus/por-upc')
      .flush([
        venta(),
        venta({
          id: 's2',
          sku: 'ARM-AVI-AZU',
          variante: 'color: azul',
          stock: 4,
        }),
      ]);

    // Regla 10: el UPC está indexado pero no es único.
    expect(componente.elegido()).toBeNull();
    expect(componente.opcionesDelEscaneo().length).toBe(2);

    componente.seleccionar(componente.opcionesDelEscaneo()[1]);
    expect(componente.elegido()?.sku).toBe('ARM-AVI-AZU');
    expect(componente.opcionesDelEscaneo()).toEqual([]);
  });

  it('un código desconocido lo dice sin romper la pantalla', () => {
    componente.busqueda.setValue('0000000000000', { emitEvent: false });
    componente.alEnviar();

    http.expectOne((p) => p.url === '/api/skus/por-upc').flush([]);

    expect(componente.error()).toContain('0000000000000');
    expect(componente.elegido()).toBeNull();
  });

  it('un texto que no es código de barras no va al lector de UPC', fakeAsync(() => {
    componente.busqueda.setValue('aviator');
    tick(250);

    http
      .expectOne(
        (p) => p.url === '/api/skus' && p.params.get('q') === 'aviator',
      )
      .flush([
        {
          id: 's1',
          sku: 'ARM-AVI-NEG',
          upc: UPC,
          producto: 'Armazón Aviator',
          variante: null,
          activo: true,
        },
      ]);

    componente.alEnviar();
    http.expectNone('/api/skus/por-upc');

    // Con un único resultado, Enter lo elige: una acción menos.
    http.expectOne('/api/skus/s1/venta').flush(venta());
    expect(componente.elegido()?.sku).toBe('ARM-AVI-NEG');
  }));

  it('elegir de la búsqueda por texto pide foto y stock antes de confirmar', () => {
    componente.elegirDeLaBusqueda({
      id: 's1',
      sku: 'ARM-AVI-NEG',
      upc: UPC,
      producto: 'Armazón Aviator',
      variante: null,
      activo: true,
    });

    http.expectOne('/api/skus/s1/venta').flush(venta());

    expect(componente.elegido()?.fotoUrl).toBe('/api/archivos/p001-400.jpg');
    expect(componente.elegido()?.stock).toBe(10);
  });

  it('registra la venta y deja la pantalla lista para el siguiente cliente', () => {
    componente.seleccionar(venta());
    componente.cantidad.setValue(2);

    componente.vender();

    const peticion = http.expectOne('/api/skus/s1/salida');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual({
      tipo: 'SALIDA_VENTA_PRESENCIAL',
      cantidad: 2,
    });
    peticion.flush({
      movimiento: { id: 'm1', tipo: 'SALIDA_VENTA_PRESENCIAL', cantidad: -2 },
      stockResultante: 8,
      publicacion: [],
    });

    expect(componente.vendido()).toEqual({
      sku: 'ARM-AVI-NEG',
      cantidad: 2,
      stock: 8,
    });
    expect(componente.elegido()).toBeNull();
    expect(componente.busqueda.value).toBe('');
  });

  it('no manda una venta mayor al stock', () => {
    componente.seleccionar(venta({ stock: 3 }));
    componente.cantidad.setValue(5);

    componente.vender();

    // El backend la rechaza igual; decirlo acá evita el viaje con el cliente
    // esperando.
    http.expectNone('/api/skus/s1/salida');
    expect(componente.error()).toContain('3');
  });

  it('muestra el mensaje del backend cuando el stock se movió mientras tanto', () => {
    componente.seleccionar(venta());
    componente.vender();

    http.expectOne('/api/skus/s1/salida').flush(
      {
        mensaje: 'No hay stock suficiente: quedan 0 y estás sacando 1.',
        campos: [],
      },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toContain('quedan 0');
    expect(componente.vendiendo()).toBeFalse();
  });

  it('un consultor no ve el buscador', () => {
    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u2', username: 'vista', rol: 'CONSULTOR' });
    fixture.detectChanges();

    expect(componente.esOperador()).toBeFalse();
    expect(fixture.nativeElement.querySelector('.buscador')).toBeNull();
  });
});
