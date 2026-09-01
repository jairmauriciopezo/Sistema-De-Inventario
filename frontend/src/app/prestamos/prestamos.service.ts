import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CerrarPrestamo,
  EstadoDeCuenta,
  GuardarTercero,
  Prestamo,
  RegistrarPrestamo,
  ResultadoPrestamo,
  Tercero,
} from './prestamos.model';

@Injectable({ providedIn: 'root' })
export class PrestamosService {
  private readonly http = inject(HttpClient);

  listarTerceros(texto?: string): Observable<Tercero[]> {
    return this.http.get<Tercero[]>('/api/terceros', {
      params: texto?.trim() ? { q: texto.trim() } : {},
    });
  }

  crearTercero(datos: GuardarTercero): Observable<Tercero> {
    return this.http.post<Tercero>('/api/terceros', datos);
  }

  /** US-17: por defecto solo los pendientes. */
  listar(pendientes = true): Observable<Prestamo[]> {
    return this.http.get<Prestamo[]>('/api/prestamos', {
      params: { pendientes: String(pendientes) },
    });
  }

  registrar(datos: RegistrarPrestamo): Observable<ResultadoPrestamo> {
    return this.http.post<ResultadoPrestamo>('/api/prestamos', datos);
  }

  /** US-18: devolución, entrega de otro, o pago en efectivo. */
  cerrar(
    prestamoId: string,
    datos: CerrarPrestamo,
  ): Observable<ResultadoPrestamo> {
    return this.http.post<ResultadoPrestamo>(
      `/api/prestamos/${prestamoId}/cierres`,
      datos,
    );
  }

  /** US-19. */
  estadoDeCuenta(terceroId: string): Observable<EstadoDeCuenta> {
    return this.http.get<EstadoDeCuenta>(
      `/api/terceros/${terceroId}/estado-cuenta`,
    );
  }
}
