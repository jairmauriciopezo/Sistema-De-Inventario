import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Publicacion } from './canales.model';
import { MargenesComponent } from './margenes.component';
import { routes } from '../app.routes';

function publicacion(parcial: Partial<Publicacion> = {}): Publicacion {
  return {
    id: 'p1',
    skuId: 's1',
    sku: 'ARM-AVI-NEG',
    producto: 'Armazón Aviator',
    variante: 'negro',
    canalId: 'c1',
    canal: 'Página web',
    canalCodigo: 'WEB',
    canalActivo: true,
    tope: null,
    topeEfectivo: null,
    reserva: 0,
    precio: 200,
    skuExterno: 'WEB-1',
    stock: 12,
    cantidadPublicada: 12,
    ultimaCantidadEnviada: null,
    sincronizable: true,
    comisionPorcentaje: 10,
    comision: 20,
    costoPromedio: 40,
    margen: 140,
    ...parcial,
  };
}

describe('MargenesComponent (US-25)', () => {
  let fixture: ComponentFixture<MargenesComponent>;
  let componente: MargenesComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [MargenesComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(MargenesComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    fixture.detectChanges();
    http.expectOne('/api/canales').flush([]);
    http
      .expectOne((p) => p.url === '/api/margenes' && !p.params.has('canalId'))
      .flush([
        publicacion(),
        publicacion({
          skuId: 's2',
          sku: 'ARM-AVI-AZU',
          canalId: 'c2',
          canal: 'Ripley Mirakl',
          precio: 50,
          comision: 5,
          margen: -25,
        }),
      ]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('resalta el margen negativo y dice cuántos venden a pérdida', () => {
    expect(componente.negativos()).toBe(1);

    const negativas = fixture.nativeElement.querySelectorAll('.cifra--cargo');
    expect(negativas.length).toBe(1);
    expect((negativas[0] as HTMLElement).textContent).toContain('-25');

    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('vendiendo a pérdida');
  });

  it('filtrar por canal vuelve a pedir el reporte de ese canal', () => {
    componente.filtro.setValue('c2');

    http
      .expectOne((p) => p.params.get('canalId') === 'c2')
      .flush([publicacion({ canalId: 'c2', canal: 'Ripley Mirakl' })]);

    expect(componente.lista().length).toBe(1);
    expect(componente.lista()[0].canal).toBe('Ripley Mirakl');
  });

  it('un SKU sin precio o sin costo se cuenta aparte, no como margen cero', () => {
    componente.filtro.setValue('c1');
    http
      .expectOne((p) => p.params.get('canalId') === 'c1')
      .flush([
        publicacion(),
        publicacion({
          skuId: 's3',
          precio: null,
          comision: null,
          margen: null,
        }),
      ]);
    fixture.detectChanges();

    // Sin precio no hay margen: mostrar cero sería inventar una ganancia.
    expect(componente.sinMargen()).toBe(1);
    expect(componente.negativos()).toBe(0);
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain(
      'sin margen todavía',
    );
  });
});
