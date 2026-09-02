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
import { SkuVenta } from '../salidas/salidas.model';
import { Publicacion } from './canales.model';
import { PreciosComponent } from './precios.component';
import { routes } from '../app.routes';

const sku: SkuVenta = {
  id: 's1',
  sku: 'ARM-AVI-NEG',
  upc: '7501234567890',
  producto: 'Armazón Aviator',
  marca: 'RayBan',
  variante: 'color: negro',
  fotoUrl: '/api/archivos/p001-400.jpg',
  stock: 12,
};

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
    precio: null,
    skuExterno: 'WEB-1',
    stock: 12,
    cantidadPublicada: 12,
    ultimaCantidadEnviada: null,
    sincronizable: true,
    comisionPorcentaje: 12.5,
    comision: null,
    costoPromedio: 40,
    margen: null,
    ...parcial,
  };
}

describe('PreciosComponent (US-24)', () => {
  let fixture: ComponentFixture<PreciosComponent>;
  let componente: PreciosComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [PreciosComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ id: 's1' })) },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PreciosComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/skus/s1/venta').flush(sku);
    http.expectOne('/api/skus/s1/publicaciones').flush([
      publicacion(),
      publicacion({
        canalId: 'c2',
        canal: 'Falabella Seller',
        canalCodigo: 'FALABELLA',
      }),
      publicacion({
        canalId: 'c3',
        canal: 'Ripley Mirakl',
        canalCodigo: 'RIPLEY',
      }),
    ]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('muestra foto, nombre, SKU y stock real, y el stock no es editable', () => {
    expect(componente.sku()!.fotoUrl).toBe('/api/archivos/p001-400.jpg');
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('ARM-AVI-NEG');
    expect(texto).toContain('Stock real');
    // El stock es la suma de los movimientos: no hay input para él.
    const inputs = fixture.nativeElement.querySelectorAll(
      'input[type="number"]',
    );
    expect(inputs.length).toBe(6); // cantidad y precio por cada uno de los tres canales
  });

  it('no manda nada si no se cambió nada', () => {
    componente.guardar();

    http.expectNone((p) => p.method === 'PUT');
    expect(componente.error()).toContain('No cambiaste nada');
  });

  it('solo viajan los canales modificados', () => {
    componente.formulario.controls['c2'].patchValue({
      cantidad: 4,
      precio: 150,
    });

    componente.guardar();

    const peticion = http.expectOne(
      (p) => p.url === '/api/skus/s1/publicaciones' && p.method === 'PUT',
    );
    expect(peticion.request.body.canales.length).toBe(1);
    expect(peticion.request.body.canales[0]).toEqual({
      canalId: 'c2',
      cantidad: 4,
      precio: 150,
    });
    peticion.flush({
      canales: [publicacion({ canalId: 'c2', tope: 4, precio: 150 })],
      porEnviar: [],
    });

    http.expectOne('/api/skus/s1/venta').flush(sku);
    http.expectOne('/api/skus/s1/publicaciones').flush([publicacion()]);
    expect(componente.aviso()).toBe('1 canal guardado.');
  });

  it('replicar copia el valor en los tres canales', () => {
    componente.formulario.controls['c1'].patchValue({ precio: 189.9 });

    componente.replicar('precio', 'c1');

    expect(componente.formulario.controls['c2'].getRawValue().precio).toBe(
      189.9,
    );
    expect(componente.formulario.controls['c3'].getRawValue().precio).toBe(
      189.9,
    );
    expect(componente.aviso()).toContain('replicado');
  });

  it('avisa antes de mandar cuando la cantidad supera el stock', () => {
    componente.formulario.controls['c1'].patchValue({ cantidad: 20 });

    // Regla 4: el tope es un techo, así que escribir 20 no publica 20.
    expect(componente.sobreStock()).toBe(20);
  });

  it('un 409 pidiendo confirmación se convierte en la pregunta, no en un error muerto', () => {
    componente.formulario.controls['c1'].patchValue({ cantidad: 20 });
    componente.guardar();

    http
      .expectOne((p) => p.method === 'PUT')
      .flush(
        {
          mensaje:
            'Estás publicando 20 y solo hay 12 en stock. La plataforma va a ver 12, porque el tope es un techo y no un piso. Confirma si es lo que quieres.',
          campos: [],
        },
        { status: 409, statusText: 'Conflict' },
      );

    // Sin esto el operador queda con un error que no sabe cómo superar.
    expect(componente.pidiendoConfirmacion()).toContain('solo hay 12');
    expect(componente.error()).toBeNull();
  });

  it('confirmar reenvía con la marca explícita', () => {
    componente.formulario.controls['c1'].patchValue({ cantidad: 20 });
    componente.guardar();
    http
      .expectOne((p) => p.method === 'PUT')
      .flush(
        { mensaje: 'Confirma si es lo que quieres.', campos: [] },
        { status: 409, statusText: 'Conflict' },
      );

    componente.confirmarSobreStock();

    const peticion = http.expectOne((p) => p.method === 'PUT');
    expect(peticion.request.body.confirmaSobreStock).toBeTrue();
    peticion.flush({ canales: [publicacion({ tope: 20 })], porEnviar: [] });
    http.expectOne('/api/skus/s1/venta').flush(sku);
    http.expectOne('/api/skus/s1/publicaciones').flush([publicacion()]);

    expect(componente.pidiendoConfirmacion()).toBeNull();
  });

  it('muestra lo que quedó en cola, sin fingir un acuse de la plataforma', () => {
    componente.formulario.controls['c1'].patchValue({ cantidad: 5 });
    componente.guardar();

    http
      .expectOne((p) => p.method === 'PUT')
      .flush({
        canales: [publicacion({ tope: 5 })],
        porEnviar: [
          {
            skuId: 's1',
            sku: 'ARM-AVI-NEG',
            canal: 'Página web',
            skuExterno: 'WEB-1',
            cantidadEnviada: null,
            cantidadCalculada: 5,
            stock: 12,
            reserva: 0,
            tope: 5,
          },
        ],
      });
    http.expectOne('/api/skus/s1/venta').flush(sku);
    http.expectOne('/api/skus/s1/publicaciones').flush([publicacion()]);
    fixture.detectChanges();

    expect(componente.porEnviar().length).toBe(1);
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    // El acuse lo da la plataforma cuando el trabajador de US-21 la llama, no
    // esta pantalla.
    expect(texto).toContain('ya está en cola');
    expect(texto).not.toContain('enviado con éxito');
  });

  it('un consultor no ve el botón de guardar', () => {
    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u2', username: 'vista', rol: 'CONSULTOR' });
    fixture.detectChanges();

    expect(componente.esOperador()).toBeFalse();
    expect(
      fixture.nativeElement.querySelector('button[type="submit"]'),
    ).toBeNull();
  });
});
