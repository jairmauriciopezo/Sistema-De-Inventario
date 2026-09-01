import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { Prestamo, Tercero } from './prestamos.model';
import { PrestamosComponent } from './prestamos.component';
import { routes } from '../app.routes';

const optica: Tercero = {
  id: 't1',
  nombre: 'Óptica del Centro',
  documentoIdentidad: '12345678',
  telefono: null,
  activo: true,
};

function prestamo(parcial: Partial<Prestamo> = {}): Prestamo {
  return {
    id: 'p1',
    terceroId: 't1',
    tercero: 'Óptica del Centro',
    skuId: 's1',
    sku: 'ARM-AVI-NEG',
    producto: 'Armazón Aviator',
    variante: 'negro',
    cantidad: 5,
    pendiente: 5,
    diasTranscurridos: 3,
    valorPendiente: 200,
    creadoEn: '2026-08-28T10:00:00-05:00',
    cierres: [],
    ...parcial,
  };
}

describe('PrestamosComponent (US-17, US-18)', () => {
  let fixture: ComponentFixture<PrestamosComponent>;
  let componente: PrestamosComponent;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [PrestamosComponent],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(PrestamosComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);

    TestBed.inject(AuthService).cargarSesion().subscribe();
    http.expectOne('/api/auth/me').flush({ id: 'u1', username: 'ana', rol: 'OPERADOR' });

    fixture.detectChanges();
    http.expectOne((p) => p.url === '/api/prestamos' && p.params.get('pendientes') === 'true')
      .flush([prestamo()]);
    http.expectOne('/api/terceros').flush([optica]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('arranca mostrando solo los pendientes, con los días transcurridos', () => {
    expect(componente.lista().length).toBe(1);
    expect(componente.soloPendientes()).toBeTrue();
    const fila = fixture.nativeElement.querySelector('tbody tr') as HTMLElement;
    expect(fila.textContent).toContain('Óptica del Centro');
    expect(fila.textContent).toContain('3');
  });

  it('exige un tercero: ni ninguno ni inventado a medias', () => {
    componente.abrirRegistro();
    componente.formulario.patchValue({ skuId: 's1', cantidad: 2 });

    componente.registrar();

    http.expectNone((p) => p.url === '/api/prestamos' && p.method === 'POST');
    expect(componente.error()).toContain('a quién');
  });

  it('registra con un tercero de la lista', () => {
    componente.abrirRegistro();
    componente.formulario.patchValue({ terceroId: 't1', skuId: 's1', cantidad: 2 });

    componente.registrar();

    const peticion = http.expectOne((p) => p.url === '/api/prestamos' && p.method === 'POST');
    expect(peticion.request.body).toEqual({
      terceroId: 't1',
      terceroNuevo: null,
      skuId: 's1',
      cantidad: 2,
    });
    peticion.flush({ prestamo: prestamo({ cantidad: 2, pendiente: 2 }), publicacion: [] });

    http.expectOne((p) => p.url === '/api/prestamos' && p.method === 'GET').flush([]);
    http.expectOne('/api/terceros').flush([optica]);
    expect(componente.aviso()).toContain('Prestado');
  });

  it('crea el tercero desde la misma pantalla', () => {
    componente.abrirRegistro();
    componente.alternarTerceroNuevo();
    componente.formulario.patchValue({
      nombre: 'Lentes del Sur',
      documentoIdentidad: '87654321',
      skuId: 's1',
      cantidad: 1,
    });

    componente.registrar();

    const peticion = http.expectOne((p) => p.url === '/api/prestamos' && p.method === 'POST');
    expect(peticion.request.body.terceroId).toBeNull();
    expect(peticion.request.body.terceroNuevo).toEqual({
      nombre: 'Lentes del Sur',
      documentoIdentidad: '87654321',
      telefono: null,
    });
    peticion.flush({ prestamo: prestamo(), publicacion: [] });
    http.expectOne((p) => p.method === 'GET' && p.url === '/api/prestamos').flush([]);
    http.expectOne('/api/terceros').flush([]);
  });

  it('no cierra más de lo pendiente', () => {
    const abierto = prestamo({ pendiente: 3 });
    componente.abrirCierre(abierto);
    componente.cierre.patchValue({ cantidad: 5 });

    componente.cerrar(abierto);

    http.expectNone((p) => p.url.includes('/cierres'));
    expect(componente.error()).toContain('Solo quedan 3');
  });

  it('la devolución manda su destino y nada de las otras ramas', () => {
    const abierto = prestamo({ pendiente: 3 });
    componente.abrirCierre(abierto);
    componente.cierre.patchValue({ tipoCierre: 'DEVOLUCION_MISMO', cantidad: 3, destino: 'MERMA' });

    componente.cerrar(abierto);

    const peticion = http.expectOne('/api/prestamos/p1/cierres');
    expect(peticion.request.body).toEqual({
      tipoCierre: 'DEVOLUCION_MISMO',
      cantidad: 3,
      destino: 'MERMA',
      skuRecibidoId: null,
      costoRecibido: null,
      montoPagado: null,
    });
    peticion.flush({ prestamo: prestamo({ pendiente: 0 }), publicacion: [] });
    http.expectOne((p) => p.method === 'GET' && p.url === '/api/prestamos').flush([]);
    expect(componente.aviso()).toContain('cerrado');
  });

  it('la entrega de otro producto exige el SKU recibido y su costo', () => {
    const abierto = prestamo({ pendiente: 3 });
    componente.abrirCierre(abierto);
    componente.cierre.patchValue({ tipoCierre: 'ENTREGA_OTRO', cantidad: 3 });

    componente.cerrar(abierto);

    http.expectNone((p) => p.url.includes('/cierres'));
    expect(componente.error()).toContain('SKU recibido');
  });

  it('el pago en efectivo exige el monto', () => {
    const abierto = prestamo({ pendiente: 3 });
    componente.abrirCierre(abierto);
    componente.cierre.patchValue({ tipoCierre: 'PAGO_EFECTIVO', cantidad: 3 });

    componente.cerrar(abierto);

    http.expectNone((p) => p.url.includes('/cierres'));
    expect(componente.error()).toContain('monto');
  });

  it('un cierre parcial lo dice y no da el préstamo por terminado', () => {
    const abierto = prestamo({ pendiente: 5 });
    componente.abrirCierre(abierto);
    componente.cierre.patchValue({ tipoCierre: 'PAGO_EFECTIVO', cantidad: 2, montoPagado: 90 });

    componente.cerrar(abierto);

    const peticion = http.expectOne('/api/prestamos/p1/cierres');
    expect(peticion.request.body.montoPagado).toBe(90);
    peticion.flush({ prestamo: prestamo({ pendiente: 3 }), publicacion: [] });
    http.expectOne((p) => p.method === 'GET' && p.url === '/api/prestamos').flush([]);

    expect(componente.aviso()).toContain('Quedan 3');
  });

  it('se pueden ver también los cerrados', () => {
    componente.alternarCerrados();

    http.expectOne((p) => p.url === '/api/prestamos' && p.params.get('pendientes') === 'false')
      .flush([prestamo({ pendiente: 0 })]);

    expect(componente.soloPendientes()).toBeFalse();
    expect(componente.lista()[0].pendiente).toBe(0);
  });

  it('un consultor no ve el botón de registrar', () => {
    TestBed.inject(AuthService).cargarSesion().subscribe();
    http.expectOne('/api/auth/me').flush({ id: 'u2', username: 'vista', rol: 'CONSULTOR' });
    fixture.detectChanges();

    const botones = Array.from(
      fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>,
    ).map((b) => b.textContent?.trim());
    expect(botones).not.toContain('Registrar préstamo');
  });
});
