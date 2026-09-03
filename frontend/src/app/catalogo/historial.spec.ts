import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import {
  ActivatedRoute,
  convertToParamMap,
  provideRouter,
} from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { Movimiento, ProductoDetalle, SkuDetalle } from './producto.model';
import { ProductoFichaComponent } from './producto-ficha.component';
import { routes } from '../app.routes';

const sku: SkuDetalle = {
  id: 's1',
  sku: 'ARM-AVI-NEG',
  upc: '7501234567890',
  varianteNombre: 'color',
  varianteValor: 'negro',
  activo: true,
  stock: 10,
  costoPromedio: 40,
  contado: true,
  canales: [],
};

const detalle: ProductoDetalle = {
  id: 'p1',
  codigo: 'P001',
  nombre: 'Armazón Aviator',
  marca: 'RayBan',
  activo: true,
  fotoUrl: null,
  stockTotal: 10,
  skus: [sku],
};

function movimiento(parcial: Partial<Movimiento> = {}): Movimiento {
  return {
    id: 'm1',
    tipo: 'INVENTARIO_INICIAL',
    cantidad: 10,
    ocurridoEn: '2026-03-01T15:00:00Z',
    canalOrigen: 'INTERNO',
    motivo: null,
    referencia: null,
    costoUnitario: null,
    costoPromedioResultante: null,
    usuario: 'Mauricio Pezo',
    saldoResultante: 10,
    anulado: false,
    anulaA: null,
    ...parcial,
  };
}

/** US-36: rastrear una diferencia de stock desde la ficha del producto. */
describe('ProductoFichaComponent · historial auditable (US-36)', () => {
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
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ id: 'p1' })) },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProductoFichaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/productos/p1/detalle').flush(detalle);
  });

  afterEach(() => http.verify());

  /** Abre el historial y responde con lo que se le pase. */
  function abrir(movimientos: Movimiento[]): void {
    componente.alternarHistorial(sku);
    http
      .expectOne((p) => p.url === '/api/skus/s1/movimientos')
      .flush(movimientos);
    fixture.detectChanges();
  }

  it('muestra el saldo con el que quedó el estante en cada movimiento', () => {
    abrir([
      movimiento(),
      movimiento({
        id: 'm2',
        tipo: 'SALIDA_VENTA_PRESENCIAL',
        cantidad: -3,
        saldoResultante: 7,
      }),
    ]);

    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Saldo');
    const celdas = Array.from(
      fixture.nativeElement.querySelectorAll('.historial tbody td'),
    ).map((c) => (c as HTMLElement).textContent?.trim());
    expect(celdas).toContain('10');
    expect(celdas).toContain('7');
  });

  it('un filtro vacío no viaja: no es lo mismo que filtrar por nada', () => {
    abrir([movimiento()]);

    componente.filtro.patchValue({ tipo: 'SALIDA_MERMA' });
    componente.cargarHistorial('s1');

    const peticion = http.expectOne(
      (p) => p.url === '/api/skus/s1/movimientos',
    );
    expect(peticion.request.params.get('tipo')).toBe('SALIDA_MERMA');
    expect(peticion.request.params.has('desde')).toBeFalse();
    expect(peticion.request.params.has('canal')).toBeFalse();
    peticion.flush([]);
  });

  it('el rango de fechas y el canal viajan como los eligió el operador', () => {
    abrir([movimiento()]);

    componente.filtro.patchValue({
      desde: '2026-03-01',
      hasta: '2026-03-31',
      canal: 'WEB',
    });
    componente.cargarHistorial('s1');

    const peticion = http.expectOne(
      (p) => p.url === '/api/skus/s1/movimientos',
    );
    expect(peticion.request.params.get('desde')).toBe('2026-03-01');
    expect(peticion.request.params.get('hasta')).toBe('2026-03-31');
    expect(peticion.request.params.get('canal')).toBe('WEB');
    peticion.flush([]);
  });

  it('sin resultados distingue el filtro de un SKU sin movimientos', () => {
    abrir([movimiento()]);

    componente.filtro.patchValue({ tipo: 'SALIDA_MERMA' });
    componente.cargarHistorial('s1');
    http.expectOne((p) => p.url === '/api/skus/s1/movimientos').flush([]);
    fixture.detectChanges();

    // "Este SKU no tiene movimientos" sería mentira: los tiene, fuera del filtro.
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Ningún movimiento entra en ese filtro');
    expect(texto).not.toContain('todavía no tiene movimientos');
  });

  it('el enlace de Excel lleva el mismo filtro que la pantalla', () => {
    abrir([movimiento()]);
    componente.filtro.patchValue({ tipo: 'SALIDA_MERMA', desde: '2026-03-01' });

    const url = componente.urlDeExcel('s1');
    expect(url).toContain('/api/skus/s1/movimientos.xlsx');
    expect(url).toContain('tipo=SALIDA_MERMA');
    expect(url).toContain('desde=2026-03-01');
  });

  it('la anulación nombra el movimiento que anula', () => {
    abrir([
      movimiento({ anulado: true }),
      movimiento({
        id: 'm2',
        cantidad: -10,
        saldoResultante: 0,
        anulaA: 'm1',
        ocurridoEn: '2026-03-05T15:00:00Z',
      }),
    ]);

    const anulacion = componente.originalDe(
      movimiento({ id: 'm2', anulaA: 'm1' }),
    );
    expect(anulacion!.id).toBe('m1');
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('anula Inventario inicial del 01/03/2026');
  });

  it('si el original quedó fuera del filtro, no se inventa su nombre', () => {
    // Solo la anulación entra en el filtro: el original no está cargado.
    abrir([movimiento({ id: 'm2', cantidad: -10, anulaA: 'm1' })]);

    expect(
      componente.originalDe(movimiento({ id: 'm2', anulaA: 'm1' })),
    ).toBeNull();
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('anulación');
    expect(texto).not.toContain('anula Inventario inicial');
  });

  it('abrir otro SKU no arrastra el filtro del anterior', () => {
    abrir([movimiento()]);
    componente.filtro.patchValue({ tipo: 'SALIDA_MERMA' });
    componente.alternarHistorial(sku); // cierra

    componente.alternarHistorial(sku); // abre de nuevo
    const peticion = http.expectOne(
      (p) => p.url === '/api/skus/s1/movimientos',
    );
    expect(peticion.request.params.has('tipo')).toBeFalse();
    peticion.flush([movimiento()]);
  });
});
