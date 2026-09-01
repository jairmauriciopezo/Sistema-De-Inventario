import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { ProveedoresComponent } from './proveedores.component';
import { Proveedor } from './compras.model';
import { routes } from '../app.routes';

const optica: Proveedor = {
  id: 'pr1',
  razonSocial: 'Óptica Mayorista SAC',
  ruc: '20512345678',
  activo: true,
  tieneDocumentos: true,
};

const nuevo: Proveedor = {
  id: 'pr2',
  razonSocial: 'Lentes del Sur EIRL',
  ruc: '20587654321',
  activo: true,
  tieneDocumentos: false,
};

describe('ProveedoresComponent', () => {
  let fixture: ComponentFixture<ProveedoresComponent>;
  let componente: ProveedoresComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [ProveedoresComponent],
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProveedoresComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    // El rol decide qué botones se pintan, así que la sesión se resuelve antes
    // de mirar el DOM.
    TestBed.inject(AuthService).cargarSesion().subscribe();
    http
      .expectOne('/api/auth/me')
      .flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne('/api/proveedores').flush([optica, nuevo]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('lista los proveedores que devuelve el backend', () => {
    expect(componente.lista().length).toBe(2);
    expect(componente.cargando()).toBeFalse();
  });

  it('no ofrece eliminar a un proveedor que ya tiene documentos', () => {
    const textos = Array.from(
      fixture.nativeElement.querySelectorAll(
        'td.acciones',
      ) as NodeListOf<HTMLElement>,
    ).map((celda) => celda.textContent ?? '');

    // optica tiene documentos, nuevo no: solo el segundo puede borrarse.
    expect(textos[0]).not.toContain('Eliminar');
    expect(textos[1]).toContain('Eliminar');
  });

  it('exige RUC de once dígitos antes de enviar nada', () => {
    componente.nuevo();
    componente.formulario.patchValue({ razonSocial: 'Marcos SAC', ruc: '123' });

    componente.guardar();

    http.expectNone('/api/proveedores');
    expect(componente.formulario.controls.ruc.invalid).toBeTrue();
  });

  it('registra un proveedor nuevo y recarga la lista', () => {
    componente.nuevo();
    componente.formulario.patchValue({
      razonSocial: 'Marcos SAC',
      ruc: '20511122233',
    });

    componente.guardar();

    const alta = http.expectOne(
      (p) => p.url === '/api/proveedores' && p.method === 'POST',
    );
    expect(alta.request.body).toEqual({
      razonSocial: 'Marcos SAC',
      ruc: '20511122233',
      activo: true,
    });
    alta.flush({ ...nuevo, razonSocial: 'Marcos SAC', ruc: '20511122233' });

    http
      .expectOne((p) => p.url === '/api/proveedores' && p.method === 'GET')
      .flush([optica]);
    expect(componente.aviso()).toContain('registrado');
    expect(componente.editando()).toBeNull();
  });

  it('muestra el mensaje del backend cuando el RUC ya existe', () => {
    componente.nuevo();
    componente.formulario.patchValue({
      razonSocial: 'Repetida SAC',
      ruc: '20512345678',
    });
    componente.guardar();

    http
      .expectOne((p) => p.method === 'POST')
      .flush(
        {
          mensaje:
            "El RUC 20512345678 ya está registrado como 'Óptica Mayorista SAC'.",
          campos: [],
        },
        { status: 409, statusText: 'Conflict' },
      );

    // El operador necesita saber con quién chocó, no solo que chocó.
    expect(componente.error()).toContain('Óptica Mayorista SAC');
    expect(componente.guardando()).toBeFalse();
  });

  it('actualiza un proveedor existente con PUT sobre su id', () => {
    componente.editar(optica);
    expect(componente.editando()).toBe('pr1');
    componente.formulario.patchValue({ activo: false });

    componente.guardar();

    const edicion = http.expectOne(
      (p) => p.url === '/api/proveedores/pr1' && p.method === 'PUT',
    );
    expect(edicion.request.body.activo).toBeFalse();
    edicion.flush({ ...optica, activo: false });
    http
      .expectOne((p) => p.url === '/api/proveedores' && p.method === 'GET')
      .flush([]);

    expect(componente.aviso()).toContain('actualizado');
  });

  it('explica por qué no se puede eliminar un proveedor con documentos', () => {
    componente.eliminar(optica);

    http
      .expectOne((p) => p.method === 'DELETE')
      .flush(
        {
          mensaje:
            'Este proveedor ya tiene documentos registrados. Desactívalo en lugar de eliminarlo.',
          campos: [],
        },
        { status: 409, statusText: 'Conflict' },
      );

    expect(componente.error()).toContain('Desactívalo');
  });

  it('pide el historial solo al desplegarlo y lo cierra sin volver a pedirlo', () => {
    componente.alternarHistorial(optica);

    http.expectOne('/api/proveedores/pr1/documentos').flush([
      {
        id: 'd1',
        proveedorId: 'pr1',
        proveedor: 'Óptica Mayorista SAC',
        tipoDocumento: 'FACTURA',
        numero: 'F001-00234',
        fechaEmision: '2026-08-30',
        estado: 'BORRADOR',
        archivoUrl: null,
        confirmadoEn: null,
        total: 1200,
        lineasSinSku: 0,
        lineas: [],
      },
    ]);
    expect(componente.historial().length).toBe(1);

    componente.alternarHistorial(optica);

    expect(componente.historialDe()).toBeNull();
    http.expectNone('/api/proveedores/pr1/documentos');
  });
});
