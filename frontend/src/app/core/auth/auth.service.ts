import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, of, switchMap, tap } from 'rxjs';
import { Usuario } from './usuario.model';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  private readonly usuarioActual = signal<Usuario | null>(null);

  readonly usuario = this.usuarioActual.asReadonly();
  readonly esOperador = computed(() => this.usuarioActual()?.rol === 'OPERADOR');

  /**
   * Angular only attaches the X-XSRF-TOKEN header when the XSRF-TOKEN cookie is
   * already there, and Spring only sets that cookie on a request that reaches
   * it. Landing straight on the login screen means no API call has happened
   * yet, so the very first POST would go out without a token and be rejected --
   * as a 401, which this app would then report as bad credentials. Priming the
   * cookie first keeps that from ever happening.
   */
  login(username: string, password: string): Observable<Usuario> {
    const peticion = this.hayTokenCsrf()
      ? this.enviarLogin(username, password)
      : this.cargarSesion().pipe(switchMap(() => this.enviarLogin(username, password)));

    return peticion;
  }

  private enviarLogin(username: string, password: string): Observable<Usuario> {
    return this.http
      .post<Usuario>('/api/auth/login', { username, password })
      .pipe(tap((usuario) => this.usuarioActual.set(usuario)));
  }

  private hayTokenCsrf(): boolean {
    return document.cookie.split('; ').some((c) => c.startsWith('XSRF-TOKEN='));
  }

  logout(): Observable<void> {
    return this.http
      .post<void>('/api/auth/logout', {})
      .pipe(tap(() => this.usuarioActual.set(null)));
  }

  /**
   * Rehydrates after a hard refresh: the identity is never kept client-side,
   * only the session cookie is, so the backend is the one asked who this is.
   */
  cargarSesion(): Observable<Usuario | null> {
    return this.http.get<Usuario>('/api/auth/me').pipe(
      tap((usuario) => this.usuarioActual.set(usuario)),
      catchError((error: HttpErrorResponse) => {
        if (error.status === 401) {
          this.usuarioActual.set(null);
          return of(null);
        }
        throw error;
      }),
    );
  }

  limpiar(): void {
    this.usuarioActual.set(null);
  }
}
