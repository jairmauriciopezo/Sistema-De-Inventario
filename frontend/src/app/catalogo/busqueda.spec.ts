import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ProductoListaComponent } from './producto-lista.component';
import { routes } from '../app.routes';

/** US-04, criterio 1: la búsqueda filtra mientras se escribe. */
describe('ProductoListaComponent · búsqueda', () => {
  let fixture: ComponentFixture<ProductoListaComponent>;
  let componente: ProductoListaComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [ProductoListaComponent],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(ProductoListaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('la carga inicial no lleva parámetro de búsqueda', () => {
    fixture.detectChanges();
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    const peticion = http.expectOne((r) => r.url === '/api/productos');
    expect(peticion.request.params.has('q')).toBeFalse();
    peticion.flush([]);
  });

  it('teclear manda una sola petición con el texto', fakeAsync(() => {
    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne((r) => r.url === '/api/productos').flush([]);

    // Tres pulsaciones seguidas son una pausa, no tres búsquedas.
    componente.busqueda.setValue('avi');
    componente.busqueda.setValue('avia');
    componente.busqueda.setValue('aviat');
    tick(200);

    const peticion = http.expectOne((r) => r.url === '/api/productos' && r.params.get('q') === 'aviat');
    peticion.flush([]);
  }));

  it('no repite la búsqueda si el texto no cambió', fakeAsync(() => {
    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne((r) => r.url === '/api/productos').flush([]);

    componente.busqueda.setValue('aviator');
    tick(200);
    http.expectOne((r) => r.params.get('q') === 'aviator').flush([]);

    componente.busqueda.setValue('aviator');
    tick(200);
    http.expectNone((r) => r.url === '/api/productos');
  }));

  it('limpiar vuelve al catálogo completo', fakeAsync(() => {
    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne((r) => r.url === '/api/productos').flush([]);

    componente.busqueda.setValue('nada');
    tick(200);
    http.expectOne((r) => r.params.get('q') === 'nada').flush([]);

    componente.limpiar();
    tick(200);
    const peticion = http.expectOne((r) => r.url === '/api/productos');
    expect(peticion.request.params.has('q')).toBeFalse();
    peticion.flush([]);
  }));
});
