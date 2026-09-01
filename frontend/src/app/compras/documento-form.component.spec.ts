import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import {
  ComponentFixture,
  TestBed,
  fakeAsync,
  tick,
} from '@angular/core/testing';
import {
  ActivatedRoute,
  Router,
  convertToParamMap,
  provideRouter,
} from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { Documento, Proveedor, SkuBusqueda } from './compras.model';
import { DocumentoFormComponent } from './documento-form.component';
import { routes } from '../app.routes';

const proveedores: Proveedor[] = [
  {
    id: 'pr1',
    razonSocial: 'Óptica Mayorista SAC',
    ruc: '20512345678',
    activo: true,
    tieneDocumentos: false,
  },
  {
    id: 'pr2',
    razonSocial: 'Baja EIRL',
    ruc: '20599999999',
    activo: false,
    tieneDocumentos: false,
  },
];

const aviator: SkuBusqueda = {
  id: 's1',
  sku: 'ARM-AVI-NEG',
  upc: '7501234567890',
  producto: 'Armazón Aviator',
  variante: 'negro',
  activo: true,
};

function documento(parcial: Partial<Documento> = {}): Documento {
  return {
    id: 'd1',
    proveedorId: 'pr1',
    proveedor: 'Óptica Mayorista SAC',
    tipoDocumento: 'FACTURA',
    numero: 'F001-00234',
    fechaEmision: '2026-08-30',
    estado: 'BORRADOR',
    archivoUrl: null,
    confirmadoEn: null,
    total: 300,
    lineasSinSku: 0,
    lineas: [
      {
        id: 'l1',
        numeroLinea: 1,
        skuId: 's1',
        sku: 'ARM-AVI-NEG',
        producto: 'Armazón Aviator',
        codigoProveedor: 'AV-100',
        descripcionOriginal: null,
        cantidad: 3,
        costoUnitario: 100,
        subtotal: 300,
      },
    ],
    ...parcial,
  };
}

async function montar(id: string | null) {
  TestBed.resetTestingModule();
  await TestBed.configureTestingModule({
    imports: [DocumentoFormComponent],
    providers: [
      provideRouter(routes),
      provideHttpClient(),
      provideHttpClientTesting(),
      {
        provide: ActivatedRoute,
        useValue: { paramMap: of(convertToParamMap(id ? { id } : {})) },
      },
    ],
  }).compileComponents();
}

describe('DocumentoFormComponent (borrador nuevo)', () => {
  let fixture: ComponentFixture<DocumentoFormComponent>;
  let componente: DocumentoFormComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    await montar(null);
    fixture = TestBed.createComponent(DocumentoFormComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/proveedores').flush(proveedores);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('solo ofrece proveedores activos', () => {
    // Un proveedor desactivado no debe poder recibir mercadería nueva.
    expect(componente.proveedores().map((p) => p.id)).toEqual(['pr1']);
  });

  it('arranca con una línea y la fecha de hoy', () => {
    expect(componente.lineas.length).toBe(1);
    expect(componente.formulario.controls.fechaEmision.value).toBe(
      new Date().toISOString().slice(0, 10),
    );
  });

  it('no envía nada si falta el proveedor o el número', () => {
    componente.guardar();

    http.expectNone('/api/documentos');
    expect(componente.formulario.controls.proveedorId.invalid).toBeTrue();
  });

  it('calcula subtotal y total en el navegador sin preguntar al backend', () => {
    componente.lineas.at(0).patchValue({ cantidad: 3, costoUnitario: 100 });
    componente.agregarLinea();
    componente.lineas.at(1).patchValue({ cantidad: 2, costoUnitario: 49.5 });

    expect(componente.subtotal(0)).toBe(300);
    expect(componente.totalDelDocumento()).toBe(399);
  });

  it('guarda el borrador aunque una línea no tenga SKU', () => {
    componente.formulario.patchValue({
      proveedorId: 'pr1',
      tipoDocumento: 'FACTURA',
      numero: 'F001-00234',
      fechaEmision: '2026-08-30',
    });
    componente.lineas.at(0).patchValue({ cantidad: 3, costoUnitario: 100 });

    expect(componente.lineasSinSku()).toBe(1);
    // La navegación real cargaría la ruta perezosa fuera del test; aquí solo
    // interesa a dónde manda al operador después de crear.
    const navegar = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(
      true,
    );

    componente.guardar();

    const alta = http.expectOne(
      (p) => p.url === '/api/documentos' && p.method === 'POST',
    );
    expect(alta.request.body.lineas[0].skuId).toBeNull();
    alta.flush(documento());

    expect(navegar).toHaveBeenCalledWith(['/compras/documentos', 'd1']);
  });

  it('busca SKUs con lo que se escribe y lo pega en la línea', fakeAsync(() => {
    componente.abrirBuscador(0);
    http.expectOne('/api/skus').flush([]);

    componente.busqueda.setValue('aviator');
    tick(200);

    const busqueda = http.expectOne(
      (p) => p.url === '/api/skus' && p.params.get('q') === 'aviator',
    );
    busqueda.flush([aviator]);
    expect(componente.resultados().length).toBe(1);

    componente.elegirSku(0, aviator);

    const linea = componente.lineas.at(0).getRawValue();
    expect(linea.skuId).toBe('s1');
    expect(linea.producto).toBe('Armazón Aviator · negro');
    expect(componente.buscandoEn()).toBeNull();
    expect(componente.lineasSinSku()).toBe(0);
  }));

  it('traduce un 403 a un mensaje sobre el rol', () => {
    componente.formulario.patchValue({
      proveedorId: 'pr1',
      numero: 'F001-1',
      fechaEmision: '2026-08-30',
    });
    componente.guardar();

    http
      .expectOne((p) => p.method === 'POST')
      .flush(null, { status: 403, statusText: 'Forbidden' });

    expect(componente.error()).toContain('operador');
  });
});

describe('DocumentoFormComponent (borrador existente)', () => {
  let fixture: ComponentFixture<DocumentoFormComponent>;
  let componente: DocumentoFormComponent;
  let http: HttpTestingController;

  async function abrir(doc: Documento) {
    await montar('d1');
    fixture = TestBed.createComponent(DocumentoFormComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/proveedores').flush(proveedores);
    http.expectOne('/api/documentos/d1').flush(doc);
    fixture.detectChanges();
  }

  afterEach(() => http.verify());

  it('carga las líneas guardadas con su SKU', async () => {
    await abrir(documento());

    expect(componente.editando()).toBeTrue();
    expect(componente.lineas.length).toBe(1);
    expect(componente.lineas.at(0).getRawValue().sku).toBe('ARM-AVI-NEG');
    expect(componente.totalDelDocumento()).toBe(300);
  });

  it('guarda los cambios con PUT y se queda en la ficha', async () => {
    await abrir(documento());
    componente.lineas.at(0).patchValue({ cantidad: 5 });

    componente.guardar();

    const edicion = http.expectOne(
      (p) => p.url === '/api/documentos/d1' && p.method === 'PUT',
    );
    expect(edicion.request.body.lineas[0].cantidad).toBe(5);
    edicion.flush(documento({ total: 500 }));

    expect(componente.aviso()).toContain('Borrador guardado');
  });

  it('sube el escaneado y muestra el enlace que devuelve el backend', async () => {
    await abrir(documento());
    const archivo = new File(['%PDF-1.4'], 'guia.pdf', {
      type: 'application/pdf',
    });
    const entrada = { target: { files: [archivo] } } as unknown as Event;

    componente.adjuntar(entrada);

    const subida = http.expectOne('/api/documentos/d1/archivo');
    expect(subida.request.body instanceof FormData).toBeTrue();
    subida.flush(documento({ archivoUrl: '/api/archivos/2026/08/guia.pdf' }));

    expect(componente.existente()!.archivoUrl).toBe(
      '/api/archivos/2026/08/guia.pdf',
    );
    expect(componente.aviso()).toContain('adjuntado');
  });

  it('un documento confirmado se ve pero no se edita', async () => {
    await abrir(
      documento({
        estado: 'CONFIRMADO',
        confirmadoEn: '2026-08-31T10:00:00-05:00',
      }),
    );

    // US-12: confirmado es definitivo; corregirlo es anularlo, no editarlo.
    expect(componente.esBorrador()).toBeFalse();
    expect(componente.formulario.disabled).toBeTrue();
    expect(componente.lineas.disabled).toBeTrue();
    expect(
      fixture.nativeElement.querySelector('button[type="submit"]'),
    ).toBeNull();
  });

  it('no deja confirmar mientras haya líneas sin SKU', async () => {
    await abrir(documento({ lineasSinSku: 1, lineas: [] }));

    const confirmar = Array.from(
      fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>,
    ).find((b) => b.textContent?.includes('Confirmar ingreso'));

    // US-12: sin SKU no se sabe a qué producto entra la mercadería.
    expect(componente.lineasSinSku()).toBe(1);
    expect(confirmar?.disabled).toBeTrue();
  });

  it('confirmar recarga el documento y muestra la publicación pendiente', async () => {
    await abrir(documento());

    componente.confirmar();

    const peticion = http.expectOne('/api/documentos/d1/confirmar');
    expect(peticion.request.method).toBe('POST');
    peticion.flush({
      documento: documento({ estado: 'CONFIRMADO', confirmadoEn: '2026-08-31T10:00:00-05:00' }),
      publicacion: [
        {
          skuId: 's1',
          sku: 'ARM-AVI-NEG',
          canal: 'Página web',
          skuExterno: 'EXT-1',
          cantidadEnviada: 0,
          cantidadCalculada: 3,
          stock: 3,
          reserva: 0,
          tope: null,
        },
      ],
    });

    expect(componente.esBorrador()).toBeFalse();
    expect(componente.formulario.disabled).toBeTrue();
    expect(componente.publicacion().length).toBe(1);
    expect(componente.aviso()).toContain('confirmado');
  });

  it('regla 5: sin cambios no se pinta la tabla de publicación', async () => {
    await abrir(documento());
    componente.confirmar();

    http.expectOne('/api/documentos/d1/confirmar').flush({
      documento: documento({ estado: 'CONFIRMADO' }),
      publicacion: [],
    });
    fixture.detectChanges();

    expect(componente.publicacion()).toEqual([]);
    expect(fixture.nativeElement.querySelector('.publicacion')).toBeNull();
  });

  it('el mensaje del backend manda cuando la confirmación se rechaza', async () => {
    await abrir(documento());
    componente.confirmar();

    http.expectOne('/api/documentos/d1/confirmar').flush(
      { mensaje: 'Asigna el SKU de la línea 2 antes de confirmar.', campos: [] },
      { status: 409, statusText: 'Conflict' },
    );

    expect(componente.error()).toContain('línea 2');
    expect(componente.confirmando()).toBeFalse();
  });

  it('anular exige motivo antes de salir del navegador', async () => {
    await abrir(documento({ estado: 'CONFIRMADO' }));

    componente.anular();

    http.expectNone('/api/documentos/d1/anular');
    expect(componente.error()).toContain('motivo');
  });

  it('anular manda el motivo y deja el documento anulado', async () => {
    await abrir(documento({ estado: 'CONFIRMADO' }));
    componente.motivoAnulacion.setValue('La mercadería volvió al proveedor');

    componente.anular();

    const peticion = http.expectOne('/api/documentos/d1/anular');
    expect(peticion.request.body).toEqual({ motivo: 'La mercadería volvió al proveedor' });
    peticion.flush({ documento: documento({ estado: 'ANULADO' }), publicacion: [] });

    expect(componente.existente()!.estado).toBe('ANULADO');
    expect(componente.aviso()).toContain('inversos');
  });

  it('el código del proveedor viaja en cada línea', async () => {
    await abrir(documento());
    componente.lineas.at(0).patchValue({ codigoProveedor: 'AV-100' });

    componente.guardar();

    const peticion = http.expectOne((p) => p.method === 'PUT');
    expect(peticion.request.body.lineas[0].codigoProveedor).toBe('AV-100');
    peticion.flush(documento());
  });
});
