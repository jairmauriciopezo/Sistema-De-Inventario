import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
import { provideRouter } from '@angular/router';
import { sesionInterceptor } from './core/auth/sesion.interceptor';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes),
    // Angular reads the XSRF-TOKEN cookie and echoes it as X-XSRF-TOKEN, which
    // is exactly what Spring Security's CookieCsrfTokenRepository expects.
    provideHttpClient(withInterceptors([sesionInterceptor])),
  ],
};
