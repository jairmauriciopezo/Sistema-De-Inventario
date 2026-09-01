import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  MovimientoDeReporte,
  RegistrarSalida,
  ResultadoSalida,
  SkuVenta,
} from './salidas.model';

@Injectable({ providedIn: 'root' })
export class SalidasService {
  private readonly http = inject(HttpClient);

  /** US-15 y US-16: la mercadería que sale, con su motivo. */
  registrar(
    skuId: string,
    datos: RegistrarSalida,
  ): Observable<ResultadoSalida> {
    return this.http.post<ResultadoSalida>(`/api/skus/${skuId}/salida`, datos);
  }

  /**
   * US-16: el código de barras escaneado. Devuelve lista porque el UPC no es
   * único entre variantes (regla 10).
   */
  porUpc(upc: string): Observable<SkuVenta[]> {
    return this.http.get<SkuVenta[]>('/api/skus/por-upc', { params: { upc } });
  }

  paraVenta(skuId: string): Observable<SkuVenta> {
    return this.http.get<SkuVenta>(`/api/skus/${skuId}/venta`);
  }

  /** US-15: los movimientos del negocio, filtrables por motivo. */
  reporte(tipo: string | null): Observable<MovimientoDeReporte[]> {
    return this.http.get<MovimientoDeReporte[]>('/api/movimientos', {
      params: tipo ? { tipo } : {},
    });
  }
}
