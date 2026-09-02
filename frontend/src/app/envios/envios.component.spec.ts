import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Envio, ResumenDeEnvios } from './envios.model';
import { EnviosComponent } from './envios.component';
import { routes } from '../app.routes';

function envio(parcial: Partial<Envio> = {}): Envio {
  return {
    id: 'e1',
    skuId: 's1',
    sku: 'ARM-AVI-NEG',
    producto: 'Armazón Aviator',
    variante: 'negro',
    canal: 'Página web',
    skuExterno: 'WEB-001',
    cantidadAnterior: 12,
    cantidad: 10,
    estado: 'FALLIDO',
    intentos: 5,
    intentosMaximos: 5,
    ultimoError: 'La tienda respondió 503.',
    enviadoEn: '2026-09-02T10:00:00-05:00',
    proximoIntentoEn: '2026-09-02T10:00:00-05:00',
    ...parcial,
  };
}

function resumen(parcial: Partial<ResumenDeEnvios> = {}): ResumenDeEnvios {
  return {
    pendientes: 0,
    fallidos: 1,
    fallados: [envio()],
    enCola: [],
    ...parcial,
  };
}

describe('EnviosComponent (US-22)', () => {
  let fixture: ComponentFixture<EnviosComponent>;
  let componente: EnviosComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [EnviosComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(EnviosComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/envios').flush(resumen());
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('muestra los conteos y nombra el SKU, el canal y el motivo', () => {
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    // "3 fallidos" no es accionable: hay que decir cuál y por qué.
    expect(texto).toContain('ARM-AVI-NEG');
    expect(texto).toContain('Página web');
    expect(texto).toContain('503');
    expect(texto).toContain('5 de 5');
  });

  it('reintentar todo suelta la cola y vuelve a leerla', () => {
    componente.reenviarTodo();

    const peticion = http.expectOne(
      (p) => p.url === '/api/envios/reenviar' && p.method === 'POST',
    );
    peticion.flush({ envios: 1, mensaje: '1 envío(s) vuelven a la cola.' });
    http.expectOne('/api/envios').flush(resumen({ fallidos: 0, fallados: [] }));

    expect(componente.aviso()).toContain('vuelven a la cola');
    expect(componente.resumen()!.fallidos).toBe(0);
  });

  it('reintentar un SKU pide el reenvío de ese SKU, no del envío', () => {
    // El valor que hay que mandar es el de hoy, no el que quedó guardado en un
    // envío viejo: por eso la acción es sobre el SKU.
    componente.reenviarSku(envio());

    const peticion = http.expectOne(
      (p) => p.url === '/api/skus/s1/reenviar' && p.method === 'POST',
    );
    peticion.flush({ envios: 1, mensaje: '1 canal(es) vuelven a la cola.' });
    http.expectOne('/api/envios').flush(resumen({ fallidos: 0, fallados: [] }));

    expect(componente.aviso()).toContain('ARM-AVI-NEG');
  });

  it('un mensaje que todavía reintenta dice cuántos intentos le quedan', () => {
    componente.cargar();
    http.expectOne('/api/envios').flush(
      resumen({
        pendientes: 1,
        fallidos: 0,
        fallados: [],
        enCola: [envio({ estado: 'PENDIENTE', intentos: 2 })],
      }),
    );
    fixture.detectChanges();

    expect(componente.intentosRestantes(envio({ intentos: 2 }))).toBe(3);
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('le quedan');
  });

  it('un envío que nunca falló no habla de reintentos', () => {
    const nuevo = envio({
      estado: 'PENDIENTE',
      intentos: 0,
      ultimoError: null,
    });
    expect(componente.tuvoTropiezos(nuevo)).toBeFalse();
  });

  it('con la cola vacía lo dice, en vez de mostrar tablas vacías', () => {
    componente.cargar();
    http
      .expectOne('/api/envios')
      .flush({ pendientes: 0, fallidos: 0, fallados: [], enCola: [] });
    fixture.detectChanges();

    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('al día');
    expect(fixture.nativeElement.querySelector('table')).toBeNull();
  });

  it('un consultor mira la cola pero no la fuerza', () => {
    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u2', username: 'vista', rol: 'CONSULTOR' });
    fixture.detectChanges();

    expect(componente.esOperador()).toBeFalse();
    const botones = Array.from(
      fixture.nativeElement.querySelectorAll(
        'button',
      ) as NodeListOf<HTMLButtonElement>,
    ).map((b) => b.textContent?.trim());
    expect(botones).not.toContain('Reintentar todo ahora');
    expect(botones).not.toContain('Reintentar');
    // Pero los números sí los ve.
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'ARM-AVI-NEG',
    );
  });
});
