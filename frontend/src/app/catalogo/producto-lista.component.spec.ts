import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Producto } from './producto.model';
import { ProductoListaComponent } from './producto-lista.component';
import { routes } from '../app.routes';

function producto(parcial: Partial<Producto>): Producto {
  return {
    id: 'p1',
    codigo: 'P001',
    nombre: 'Armazón Aviator',
    marca: 'RayBan',
    activo: true,
    skus: [],
    ...parcial,
  };
}

describe('ProductoListaComponent', () => {
  let fixture: ComponentFixture<ProductoListaComponent>;
  let componente: ProductoListaComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ProductoListaComponent],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(ProductoListaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('carga el catálogo al abrirse', () => {
    fixture.detectChanges();
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });

    const peticion = http.expectOne('/api/productos');
    expect(peticion.request.method).toBe('GET');
    peticion.flush([producto({})]);

    expect(componente.lista().length).toBe(1);
    expect(componente.cargando()).toBeFalse();
  });

  it('un producto sin variantes no se anuncia como "1 variante"', () => {
    // Sin variantes igual hay un SKU: es lo que recibe los movimientos.
    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne('/api/productos').flush([]);

    const sinVariantes = producto({
      skus: [
        { id: 's1', sku: 'ARM-AVI', upc: null, varianteNombre: null, varianteValor: null, activo: true },
      ],
    });

    expect(componente.variantes(sinVariantes)).toBe('Sin variantes');
  });

  it('lista los valores de las variantes cuando las hay', () => {
    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne('/api/productos').flush([]);

    const conVariantes = producto({
      skus: [
        { id: 's1', sku: 'A-NEG', upc: '750', varianteNombre: 'color', varianteValor: 'negro', activo: true },
        { id: 's2', sku: 'A-AZU', upc: '750', varianteNombre: 'color', varianteValor: 'azul', activo: true },
      ],
    });

    expect(componente.variantes(conVariantes)).toBe('negro, azul');
  });

  it('un fallo de carga deja un mensaje y no cuelga el estado', () => {
    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne('/api/productos').error(new ProgressEvent('error'));

    expect(componente.error()).toContain('No se pudo cargar');
    expect(componente.cargando()).toBeFalse();
  });

  it('el consultor no ve la acción de crear', () => {
    const auth = TestBed.inject(AuthService);
    expect(auth.esOperador()).toBeFalse();

    fixture.detectChanges();
    // US-09: la lista pide tambien el avance del conteo.
    http.expectOne('/api/inventario-inicial/progreso').flush({ contados: 0, pendientes: 0 });
    http.expectOne('/api/productos').flush([]);

    const html = (fixture.nativeElement as HTMLElement).innerHTML;
    expect(html).not.toContain('Crear producto');
  });
});
