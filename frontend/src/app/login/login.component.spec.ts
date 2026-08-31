import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { LoginComponent } from './login.component';
import { routes } from '../app.routes';

const SIN_SESION = { status: 401, statusText: 'Unauthorized' };

describe('LoginComponent', () => {
  let fixture: ComponentFixture<LoginComponent>;
  let componente: LoginComponent;
  let http: HttpTestingController;
  let router: Router;

  /** Pretends Spring already set the CSRF cookie on a previous call. */
  function conCookieCsrf(): void {
    document.cookie = 'XSRF-TOKEN=token-de-prueba; path=/';
  }

  function sinCookieCsrf(): void {
    document.cookie = 'XSRF-TOKEN=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT';
  }

  beforeEach(async () => {
    sinCookieCsrf();

    await TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(LoginComponent);
    componente = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    spyOn(router, 'navigate');
  });

  afterEach(() => {
    http.verify();
    sinCookieCsrf();
  });

  /** Answers the "who am I" call that ngOnInit fires. */
  function arrancarSinSesion(): void {
    fixture.detectChanges();
    http.expectOne('/api/auth/me').flush(null, SIN_SESION);
  }

  it('el saldo del libro es la suma de sus asientos', () => {
    arrancarSinSesion();

    const suma = componente.asientos.reduce((total, a) => total + a.cantidad, 0);
    expect(componente.saldo).toBe(suma);
    expect(componente.saldo).toBe(14);
  });

  it('con sesion viva manda al panel sin pedir credenciales', () => {
    fixture.detectChanges();

    http
      .expectOne('/api/auth/me')
      .flush({ id: 'x', username: 'ana', nombre: 'Ana', rol: 'CONSULTOR' });

    expect(router.navigate).toHaveBeenCalledWith(['/panel']);
  });

  it('no envia nada con el formulario vacio', () => {
    arrancarSinSesion();

    componente.entrar();

    http.expectNone('/api/auth/login');
    expect(componente.formulario.touched).toBeTrue();
  });

  it('envia las credenciales y navega al panel', () => {
    arrancarSinSesion();
    conCookieCsrf();

    componente.formulario.setValue({ username: 'operador', password: 'secreta' });
    componente.entrar();

    const peticion = http.expectOne('/api/auth/login');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual({ username: 'operador', password: 'secreta' });

    peticion.flush({ id: 'x', username: 'operador', nombre: 'Op', rol: 'OPERADOR' });

    expect(router.navigate).toHaveBeenCalledWith(['/panel']);
  });

  it('sin cookie XSRF pide una antes de mandar las credenciales', () => {
    // Sin esto el primer POST sale sin token, Spring lo rechaza con 401 y la
    // pantalla acusaria de credenciales malas a quien las escribio bien.
    arrancarSinSesion();

    componente.formulario.setValue({ username: 'operador', password: 'secreta' });
    componente.entrar();

    http.expectOne('/api/auth/me').flush(null, SIN_SESION);
    http
      .expectOne('/api/auth/login')
      .flush({ id: 'x', username: 'operador', nombre: 'Op', rol: 'OPERADOR' });

    expect(router.navigate).toHaveBeenCalledWith(['/panel']);
  });

  it('un 401 muestra el error y no deja el boton bloqueado', () => {
    arrancarSinSesion();
    conCookieCsrf();

    componente.formulario.setValue({ username: 'operador', password: 'mala' });
    componente.entrar();

    http.expectOne('/api/auth/login').flush(null, SIN_SESION);

    expect(componente.error()).toContain('incorrectos');
    expect(componente.enviando()).toBeFalse();
  });

  it('distingue un fallo de red de unas credenciales malas', () => {
    arrancarSinSesion();
    conCookieCsrf();

    componente.formulario.setValue({ username: 'operador', password: 'secreta' });
    componente.entrar();

    http.expectOne('/api/auth/login').error(new ProgressEvent('error'), { status: 0 });

    expect(componente.error()).toContain('conectar');
  });
});
