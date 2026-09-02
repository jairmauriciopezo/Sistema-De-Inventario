import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ResultadoReenvio, ResumenDeEnvios } from './envios.model';

@Injectable({ providedIn: 'root' })
export class EnviosService {
  private readonly http = inject(HttpClient);

  resumen(): Observable<ResumenDeEnvios> {
    return this.http.get<ResumenDeEnvios>('/api/envios');
  }

  /** US-22: forzar toda la cola en espera. */
  reenviarTodo(): Observable<ResultadoReenvio> {
    return this.http.post<ResultadoReenvio>('/api/envios/reenviar', {});
  }

  /** US-22: forzar un SKU, con el valor que vale hoy. */
  reenviarSku(skuId: string): Observable<ResultadoReenvio> {
    return this.http.post<ResultadoReenvio>(`/api/skus/${skuId}/reenviar`, {});
  }
}
