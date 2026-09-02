import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ProductoFichaComponent } from './producto-ficha.component';
import { ProductoDetalle } from './producto.model';
import { routes } from '../app.routes';

const detalle: ProductoDetalle = {
  id: 'p1',
  codigo: 'P001',
  nombre: 'Armazón Aviator',
  marca: 'RayBan',
  activo: true,
  fotoUrl: null,
  stockTotal: 15,
  skus: [
    {
      id: 's1',
      sku: 'ARM-AVI-AZU',
      upc: '7501234567890',
      varianteNombre: 'color',
      varianteValor: 'azul',
      activo: true,
      stock: 5,
      costoPromedio: null,
      contado: false,
      canales: [
        {
          canal: 'WEB',
          nombre: 'Página web',
          precio: null,
          skuExterno: null,
          canalActivo: false,
          // Sin precio no hay margen, que no es lo mismo que margen cero.
          comisionPorcentaje: 0,
          comision: null,
          costoPromedio: null,
          margen: null,
        },
      ],
    },
    {
      id: 's2',
      sku: 'ARM-AVI-NEG',
      upc: '7501234567890',
      varianteNombre: 'color',
      varianteValor: 'negro',
      activo: true,
      stock: 10,
      costoPromedio: 52.5,
      contado: false,
      canales: [
        {
          canal: 'WEB',
          nombre: 'Página web',
          precio: 189.9,
          skuExterno: 'W-1',
          canalActivo: true,
          // US-25: 189.90 − 12.5% − 40.00 de costo.
          comisionPorcentaje: 12.5,
          comision: 23.74,
          costoPromedio: 40,
          margen: 126.16,
        },
      ],
    },
  ],
};

describe('ProductoFichaComponent', () => {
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
  });

  afterEach(() => http.verify());

  function cargar(): void {
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
    fixture.detectChanges();
  }

  it('carga la ficha al abrirse', () => {
    cargar();
    expect(componente.producto()?.nombre).toBe('Armazón Aviator');
    expect(componente.cargando()).toBeFalse();
  });

  it('muestra el stock de cada variante y el total', () => {
    cargar();
    const html = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(html).toContain('ARM-AVI-AZU');
    expect(html).toContain('ARM-AVI-NEG');
    expect(componente.producto()?.stockTotal).toBe(15);
  });

  it('no pide el historial hasta que se despliega', () => {
    cargar();
    http.expectNone('/api/skus/s1/movimientos');

    componente.alternarHistorial(detalle.skus[0]);
    http.expectOne('/api/skus/s1/movimientos').flush([]);

    expect(componente.skuAbierto()).toBe('s1');
    expect(componente.historial().length).toBe(0);
  });

  it('cerrar el historial no vuelve a pedirlo', () => {
    cargar();
    componente.alternarHistorial(detalle.skus[0]);
    http.expectOne('/api/skus/s1/movimientos').flush([]);

    componente.alternarHistorial(detalle.skus[0]);
    expect(componente.skuAbierto()).toBeNull();
    http.expectNone('/api/skus/s1/movimientos');
  });

  it('traduce los tipos del backlog a como los lee una persona', () => {
    cargar();
    expect(componente.nombreDeTipo('INVENTARIO_INICIAL')).toBe('Inventario inicial');
    expect(componente.nombreDeTipo('SALIDA_MERMA')).toBe('Merma o daño');
    // Un tipo que aparezca en el futuro se muestra tal cual, no se traga.
    expect(componente.nombreDeTipo('SALIDA_VENTA_CANAL')).toBe('SALIDA_VENTA_CANAL');
  });

  it('escribe el signo de la cantidad como en un libro', () => {
    cargar();
    expect(componente.signo(12)).toBe('+12');
    expect(componente.signo(-3)).toBe('-3');
  });

  it('nombra la variante y el caso sin variantes', () => {
    cargar();
    expect(componente.etiqueta(detalle.skus[0])).toBe('color: azul');
    expect(componente.etiqueta({ ...detalle.skus[0], varianteValor: null })).toBe('Sin variantes');
  });
});
