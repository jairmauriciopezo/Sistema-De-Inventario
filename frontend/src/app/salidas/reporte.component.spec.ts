import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MovimientoDeReporte } from './salidas.model';
import { ReporteComponent } from './reporte.component';
import { routes } from '../app.routes';

function fila(parcial: Partial<MovimientoDeReporte> = {}): MovimientoDeReporte {
  return {
    id: 'm1',
    skuId: 's1',
    sku: 'ARM-AVI-NEG',
    producto: 'Armazón Aviator',
    variante: 'negro',
    tipo: 'SALIDA_MERMA',
    cantidad: -3,
    ocurridoEn: '2026-08-31T10:00:00-05:00',
    canalOrigen: 'INTERNO',
    motivo: 'Armazón quebrado',
    referencia: null,
    costoUnitario: 40,
    usuario: 'Demo Operador',
    ...parcial,
  };
}

describe('ReporteComponent (US-15)', () => {
  let fixture: ComponentFixture<ReporteComponent>;
  let componente: ReporteComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [ReporteComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ReporteComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    fixture.detectChanges();
    http
      .expectOne((p) => p.url === '/api/movimientos' && !p.params.has('tipo'))
      .flush([fila()]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('arranca sin filtro y trae todos los movimientos', () => {
    expect(componente.lista().length).toBe(1);
    expect(componente.cargando()).toBeFalse();
  });

  it('filtrar por motivo vuelve a pedir con ese tipo', () => {
    componente.filtro.setValue('SALIDA_MERMA');

    const peticion = http.expectOne(
      (p) =>
        p.url === '/api/movimientos' && p.params.get('tipo') === 'SALIDA_MERMA',
    );
    peticion.flush([fila(), fila({ id: 'm2' })]);

    expect(componente.lista().length).toBe(2);
  });

  it('volver a «todos» quita el parámetro', () => {
    componente.filtro.setValue('SALIDA_MERMA');
    http.expectOne((p) => p.params.get('tipo') === 'SALIDA_MERMA').flush([]);

    componente.filtro.setValue('');
    http
      .expectOne((p) => p.url === '/api/movimientos' && !p.params.has('tipo'))
      .flush([fila()]);

    expect(componente.lista().length).toBe(1);
  });

  it('traduce los códigos de motivo a lo que se lee en pantalla', () => {
    expect(componente.nombreDeMotivo('SALIDA_MERMA')).toBe('Merma o daño');
    expect(componente.nombreDeMotivo('ENTRADA_COMPRA')).toBe(
      'Entrada por compra',
    );
    // Un tipo que E5 agregue todavía no traducido sale tal cual, no vacío.
    expect(componente.nombreDeMotivo('SALIDA_VENTA_CANAL')).toBe(
      'SALIDA_VENTA_CANAL',
    );
  });

  it('una salida se pinta en tinta roja, como en un libro llevado a mano', () => {
    const celda = fixture.nativeElement.querySelector(
      '.cifra--cargo',
    ) as HTMLElement;
    expect(celda).not.toBeNull();
    expect(celda.textContent?.trim()).toBe('-3');
    expect(componente.esSalida(fila())).toBeTrue();
    expect(componente.esSalida(fila({ cantidad: 5 }))).toBeFalse();
  });

  it('ofrece los cuatro motivos de US-15 en el filtro', () => {
    const opciones = Array.from(
      fixture.nativeElement.querySelectorAll(
        'select option',
      ) as NodeListOf<HTMLOptionElement>,
    ).map((o) => o.textContent?.trim());

    expect(opciones).toEqual([
      'Todos los movimientos',
      'Venta presencial',
      'Merma o daño',
      'Uso interno',
      'Préstamo a tercero',
    ]);
  });
});
