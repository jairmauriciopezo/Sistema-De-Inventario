import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from './auth.service';

/** Sends anyone without a live session to the login screen. */
export const sesionGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (auth.usuario()) {
    return true;
  }

  // On a hard refresh the signal is empty but the cookie may still be valid.
  return auth
    .cargarSesion()
    .pipe(map((usuario) => (usuario ? true : router.createUrlTree(['/entrar']))));
};
