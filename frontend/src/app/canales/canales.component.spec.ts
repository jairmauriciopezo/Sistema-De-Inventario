import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Canal, Publicacion } from './canales.model';
import { CanalesComponent } from './canales.component';
import { routes } from '../app.routes';

function canal(parcial: Partial<Canal> = {}): Canal {
  return {
    id: 'c1',
    codigo: 'WEB',
    nombre: 'Página web',
    topePorDefecto: null,
    comisionPorcentaje: 0,
    activo: false,
    skusPublicados: 2,
    skusSinCodigo: 1,
    ...parcial,
  };
}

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
    canalActivo: false,
    tope: null,
    topeEfectivo: null,
    reserva: 0,
    precio: null,
    skuExterno: null,
    stock: 12,
    cantidadPublicada: 12,
    ultimaCantidadEnviada: null,
    sincronizable: false,
    comisionPorcentaje: 0,
    comision: null,
    costoPromedio: null,
    margen: null,
    ...parcial,
  };
}

describe('CanalesComponent (US-20, US-23)', () => {
  let fixture: ComponentFixture<CanalesComponent>;
  let componente: CanalesComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [CanalesComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CanalesComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/canales').flush([canal()]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('señala cuántos SKU no se sincronizan por falta de código', () => {
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('2');
    expect(texto).toContain('sin código externo');
  });

  it('un tope vacío viaja como null, que es «sin tope» y no cero', () => {
    componente.editar(canal());
    componente.formulario.patchValue({
      topePorDefecto: null,
      comisionPorcentaje: 12.5,
      activo: true,
    });

    componente.guardarCanal(canal());

    const peticion = http.expectOne(
      (p) => p.url === '/api/canales/c1' && p.method === 'PUT',
    );
    expect(peticion.request.body).toEqual({
      topePorDefecto: null,
      comisionPorcentaje: 12.5,
      activo: true,
    });
    peticion.flush(canal({ activo: true }));
    http.expectOne('/api/canales').flush([canal({ activo: true })]);
    expect(componente.aviso()).toContain('actualizado');
  });

  it('cero sí viaja como cero: no publicar nada es una decisión', () => {
    componente.editar(canal());
    componente.formulario.patchValue({
      topePorDefecto: 0,
      comisionPorcentaje: 0,
      activo: false,
    });

    componente.guardarCanal(canal());

    const peticion = http.expectOne((p) => p.method === 'PUT');
    expect(peticion.request.body.topePorDefecto).toBe(0);
    peticion.flush(canal({ topePorDefecto: 0 }));
    http.expectOne('/api/canales').flush([canal({ topePorDefecto: 0 })]);
  });

  it('no manda una comisión fuera de 0 a 100', () => {
    componente.editar(canal());
    componente.formulario.patchValue({ comisionPorcentaje: 150 });

    componente.guardarCanal(canal());

    http.expectNone((p) => p.method === 'PUT');
    expect(componente.error()).toContain('comisión');
  });

  it('desplegar los SKU los pide, y el filtro pide solo los que no se sincronizan', () => {
    componente.verPublicaciones(canal());

    http
      .expectOne(
        (p) =>
          p.url === '/api/canales/c1/publicaciones' &&
          !p.params.has('sinCodigo'),
      )
      .flush([
        publicacion(),
        publicacion({
          skuId: 's2',
          sku: 'ARM-AVI-AZU',
          skuExterno: 'WEB-2',
          sincronizable: true,
        }),
      ]);
    expect(componente.publicaciones().length).toBe(2);

    componente.alternarSinCodigo('c1');

    http
      .expectOne((p) => p.params.get('sinCodigo') === 'true')
      .flush([publicacion()]);
    expect(componente.publicaciones().length).toBe(1);
    expect(componente.publicaciones()[0].sincronizable).toBeFalse();
  });

  it('la importación reporta lo asignado y deja los ambiguos a mano', () => {
    const archivo = new File(['x'], 'codigos.xlsx');
    componente.importar(
      { target: { files: [archivo], value: '' } } as unknown as Event,
      canal(),
    );

    const peticion = http.expectOne('/api/canales/c1/publicaciones/importar');
    expect(peticion.request.body instanceof FormData).toBeTrue();
    peticion.flush({
      asignados: 3,
      // Regla 10: un UPC compartido entre variantes no se asigna solo.
      ambiguos: [
        {
          fila: 5,
          codigoExterno: 'WEB-AVI',
          upc: '7501234567890',
          skus: ['ARM-AVI-NEG', 'ARM-AVI-AZU'],
        },
      ],
      sinPareja: [{ fila: 8, codigoExterno: 'WEB-XXX', upc: '000', skus: [] }],
    });
    http.expectOne('/api/canales').flush([canal()]);
    http
      .expectOne((p) => p.url === '/api/canales/c1/publicaciones')
      .flush([publicacion()]);

    expect(componente.importacion()!.asignados).toBe(3);
    expect(componente.importacion()!.ambiguos.length).toBe(1);
    expect(componente.aviso()).toContain('3 código(s) asignados');
  });

  it('muestra el mensaje del backend cuando el archivo no sirve', () => {
    const archivo = new File(['x'], 'malo.xlsx');
    componente.importar(
      { target: { files: [archivo], value: '' } } as unknown as Event,
      canal(),
    );

    http.expectOne('/api/canales/c1/publicaciones/importar').flush(
      {
        mensaje: 'Al archivo le faltan columnas: codigo_externo, upc.',
        campos: [],
      },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toContain('codigo_externo');
    expect(componente.importando()).toBeFalse();
  });

  it('un operador encuentra el importador dentro del panel del canal', () => {
    // Vive ahí y no en la cabecera: se llega a él justo después de ver cuántos
    // SKU no se sincronizan.
    expect(
      fixture.nativeElement.querySelector('input[type="file"]'),
    ).toBeNull();

    componente.verPublicaciones(canal());
    http
      .expectOne((p) => p.url === '/api/canales/c1/publicaciones')
      .flush([publicacion()]);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('input[type="file"]'),
    ).not.toBeNull();
  });

  it('el resultado del cruce se muestra dentro del canal que lo produjo', () => {
    const archivo = new File(['x'], 'codigos.xlsx');
    componente.importar(
      { target: { files: [archivo], value: '' } } as unknown as Event,
      canal(),
    );

    http
      .expectOne('/api/canales/c1/publicaciones/importar')
      .flush({ asignados: 1, ambiguos: [], sinPareja: [] });
    http.expectOne('/api/canales').flush([canal()]);
    http
      .expectOne((p) => p.url === '/api/canales/c1/publicaciones')
      .flush([publicacion()]);

    expect(componente.importadoEn()).toBe('c1');
  });

  it('un consultor no ve configurar ni importar', () => {
    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u2', username: 'vista', rol: 'CONSULTOR' });
    fixture.detectChanges();

    expect(componente.esOperador()).toBeFalse();

    // Aun con el panel desplegado, el importador no está para el consultor.
    componente.verPublicaciones(canal());
    http
      .expectOne((p) => p.url === '/api/canales/c1/publicaciones')
      .flush([publicacion()]);
    fixture.detectChanges();
    expect(
      fixture.nativeElement.querySelector('input[type="file"]'),
    ).toBeNull();

    const botones = Array.from(
      fixture.nativeElement.querySelectorAll(
        'button',
      ) as NodeListOf<HTMLButtonElement>,
    ).map((b) => b.textContent?.trim());
    expect(botones).not.toContain('Configurar');
    // Pero sí puede mirar.
    expect(botones).toContain('Ocultar SKU');
  });
});
