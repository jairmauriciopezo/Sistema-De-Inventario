import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { CodigosComponent } from './codigos.component';
import { Mapeo, Proveedor, SkuBusqueda } from './compras.model';
import { routes } from '../app.routes';

const proveedor: Proveedor = {
  id: 'pr1',
  razonSocial: 'Óptica Mayorista SAC',
  ruc: '20512345678',
  activo: true,
  tieneDocumentos: true,
};

const guardado: Mapeo = {
  id: 'm1',
  codigoProveedor: 'AV-100',
  skuId: 's1',
  sku: 'ARM-AVI-NEG',
  producto: 'Armazón Aviator',
  variante: 'negro',
};

const azul: SkuBusqueda = {
  id: 's2',
  sku: 'ARM-AVI-AZU',
  upc: null,
  producto: 'Armazón Aviator',
  variante: 'azul',
  activo: true,
};

describe('CodigosComponent (US-13)', () => {
  let fixture: ComponentFixture<CodigosComponent>;
  let componente: CodigosComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [CodigosComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: 'pr1' })) } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CodigosComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http.expectOne('/api/auth/me').flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/proveedores/pr1').flush(proveedor);
    http.expectOne('/api/proveedores/pr1/codigos').flush([guardado]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('muestra las equivalencias guardadas del proveedor', () => {
    expect(componente.lista().length).toBe(1);
    const fila = fixture.nativeElement.querySelector('tbody tr') as HTMLElement;
    expect(fila.textContent).toContain('AV-100');
    expect(fila.textContent).toContain('ARM-AVI-NEG');
  });

  it('no envía nada sin código o sin SKU', () => {
    componente.nuevo();
    componente.formulario.patchValue({ codigoProveedor: 'AV-200' });

    componente.guardar();

    http.expectNone('/api/proveedores/pr1/codigos');
    expect(componente.formulario.controls.skuId.invalid).toBeTrue();
  });

  it('la corrección va como PUT del mismo código, no como una segunda fila', () => {
    componente.editar(guardado);
    expect(componente.formulario.getRawValue().codigoProveedor).toBe('AV-100');

    // El operador se dio cuenta de que ese código era el azul.
    componente.elegirSku(azul);
    componente.guardar();

    const peticion = http.expectOne(
      (p) => p.url === '/api/proveedores/pr1/codigos' && p.method === 'PUT',
    );
    expect(peticion.request.body).toEqual({ codigoProveedor: 'AV-100', skuId: 's2' });
    peticion.flush({ ...guardado, skuId: 's2', sku: 'ARM-AVI-AZU', variante: 'azul' });

    http.expectOne((p) => p.method === 'GET').flush([]);
    expect(componente.aviso()).toContain('guardada');
  });

  it('busca SKUs con lo que se escribe', fakeAsync(() => {
    componente.nuevo();
    componente.busqueda.setValue('azul');
    tick(200);

    http.expectOne((p) => p.url === '/api/skus' && p.params.get('q') === 'azul').flush([azul]);
    expect(componente.resultados().length).toBe(1);

    componente.elegirSku(azul);
    expect(componente.formulario.getRawValue().skuId).toBe('s2');
    expect(componente.resultados()).toEqual([]);
  }));

  it('elimina una equivalencia y recarga', () => {
    componente.eliminar(guardado);

    http.expectOne(
      (p) => p.url === '/api/proveedores/pr1/codigos/m1' && p.method === 'DELETE',
    ).flush(null);
    http.expectOne((p) => p.method === 'GET').flush([]);

    expect(componente.aviso()).toContain('eliminada');
  });

  it('traduce un 403 a un mensaje sobre el rol', () => {
    componente.nuevo();
    componente.formulario.patchValue({ codigoProveedor: 'AV-200', skuId: 's2' });
    componente.guardar();

    http.expectOne((p) => p.method === 'PUT').flush(null, { status: 403, statusText: 'Forbidden' });

    expect(componente.error()).toContain('operador');
  });
});
