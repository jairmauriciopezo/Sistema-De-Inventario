import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { EstadoCuentaComponent } from './estado-cuenta.component';
import { EstadoDeCuenta } from './prestamos.model';
import { routes } from '../app.routes';

const cuenta: EstadoDeCuenta = {
  tercero: {
    id: 't1',
    nombre: 'Óptica del Centro',
    documentoIdentidad: '12345678',
    telefono: '999888777',
    activo: true,
  },
  prestamos: [
    {
      id: 'p1',
      terceroId: 't1',
      tercero: 'Óptica del Centro',
      skuId: 's1',
      sku: 'ARM-AVI-NEG',
      producto: 'Armazón Aviator',
      variante: 'negro',
      cantidad: 5,
      pendiente: 2,
      diasTranscurridos: 12,
      valorPendiente: 80,
      creadoEn: '2026-08-20T10:00:00-05:00',
      cierres: [
        {
          id: 'c1',
          tipoCierre: 'DEVOLUCION_MISMO',
          cantidad: 2,
          destino: 'VENDIBLE',
          skuRecibido: null,
          costoRecibido: null,
          montoPagado: null,
          creadoEn: '2026-08-25T10:00:00-05:00',
        },
        {
          id: 'c2',
          tipoCierre: 'PAGO_EFECTIVO',
          cantidad: 1,
          destino: null,
          skuRecibido: null,
          costoRecibido: null,
          montoPagado: 90,
          creadoEn: '2026-08-27T10:00:00-05:00',
        },
      ],
    },
  ],
  unidadesPendientes: 2,
  valorPendiente: 80,
  unidadesDevueltasEnProducto: 2,
  unidadesPagadasEnEfectivo: 1,
  totalPagadoEnEfectivo: 90,
};

describe('EstadoCuentaComponent (US-19)', () => {
  let fixture: ComponentFixture<EstadoCuentaComponent>;
  let componente: EstadoCuentaComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [EstadoCuentaComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: 't1' })) } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(EstadoCuentaComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    fixture.detectChanges();
    http.expectOne('/api/terceros/t1/estado-cuenta').flush(cuenta);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('separa lo devuelto en producto, lo pagado en efectivo y lo pendiente', () => {
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Unidades pendientes');
    expect(texto).toContain('Devuelto en producto');
    expect(texto).toContain('Pagado en efectivo');
    expect(componente.estado()!.unidadesPendientes).toBe(2);
    expect(componente.estado()!.unidadesDevueltasEnProducto).toBe(2);
    expect(componente.estado()!.unidadesPagadasEnEfectivo).toBe(1);
  });

  it('muestra lo pendiente valorizado al costo', () => {
    const totales = fixture.nativeElement.querySelectorAll('.total__cifra');
    // 2 unidades x 40.00 de costo promedio.
    expect((totales[1] as HTMLElement).textContent?.trim()).toBe('80.00');
  });

  it('un préstamo con cierres parciales se marca como parcial, no como cerrado', () => {
    const estado = fixture.nativeElement.querySelector('.estado') as HTMLElement;
    expect(estado.textContent?.trim()).toBe('Parcial');
  });

  it('lista cada cierre con lo que lo distingue', () => {
    const cierres = fixture.nativeElement.querySelectorAll('.cierres li');
    expect(cierres.length).toBe(2);
    expect((cierres[0] as HTMLElement).textContent).toContain('volvió como vendible');
    expect((cierres[1] as HTMLElement).textContent).toContain('Pagó en efectivo');
    expect((cierres[1] as HTMLElement).textContent).toContain('90.00');
  });

  it('lo pendiente se pinta en tinta roja', () => {
    const cargo = fixture.nativeElement.querySelector('.cifra--cargo') as HTMLElement;
    expect(cargo.textContent?.trim()).toBe('2');
  });
});
