import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * US-35: the session expires by inactivity. When it does, the next call comes
 * back 401 and the person is sent to the login screen knowing why, instead of
 * facing a screen that silently stops working.
 */
export const sesionInterceptor: HttpInterceptorFn = (peticion, siguiente) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  return siguiente(peticion).pipe(
    catchError((error: HttpErrorResponse) => {
      const esIntentoDeLogin = peticion.url.endsWith('/api/auth/login');
      const esConsultaDeSesion = peticion.url.endsWith('/api/auth/me');

      if (error.status === 401 && !esIntentoDeLogin && !esConsultaDeSesion) {
        auth.limpiar();
        router.navigate(['/entrar'], { queryParams: { expirada: 1 } });
      }

      return throwError(() => error);
    }),
  );
};
