import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Canal,
  GuardarCanal,
  GuardarCanales,
  GuardarPublicacion,
  Publicacion,
  ResultadoEdicionRapida,
  ResultadoImportacion,
} from './canales.model';

@Injectable({ providedIn: 'root' })
export class CanalesService {
  private readonly http = inject(HttpClient);

  listar(): Observable<Canal[]> {
    return this.http.get<Canal[]>('/api/canales');
  }

  /** US-20: el tope por defecto del canal, y su comisión para US-25. */
  guardarCanal(id: string, datos: GuardarCanal): Observable<Canal> {
    return this.http.put<Canal>(`/api/canales/${id}`, datos);
  }

  publicacionesDeCanal(
    canalId: string,
    soloSinCodigo = false,
  ): Observable<Publicacion[]> {
    return this.http.get<Publicacion[]>(
      `/api/canales/${canalId}/publicaciones`,
      {
        params: soloSinCodigo ? { sinCodigo: 'true' } : {},
      },
    );
  }

  publicacionesDeSku(skuId: string): Observable<Publicacion[]> {
    return this.http.get<Publicacion[]>(`/api/skus/${skuId}/publicaciones`);
  }

  guardar(
    skuId: string,
    canalId: string,
    datos: GuardarPublicacion,
  ): Observable<Publicacion> {
    return this.http.put<Publicacion>(
      `/api/skus/${skuId}/publicaciones/${canalId}`,
      datos,
    );
  }

  /** US-24: precio y cantidad de varios canales, de una vez. */
  guardarCanales(
    skuId: string,
    datos: GuardarCanales,
  ): Observable<ResultadoEdicionRapida> {
    return this.http.put<ResultadoEdicionRapida>(
      `/api/skus/${skuId}/publicaciones`,
      datos,
    );
  }

  /** US-25: los productos ordenados por margen. */
  margenes(canalId?: string | null): Observable<Publicacion[]> {
    return this.http.get<Publicacion[]>('/api/margenes', {
      params: canalId ? { canalId } : {},
    });
  }

  /** US-23: cruza el catálogo exportado por la plataforma, por UPC. */
  importar(canalId: string, archivo: File): Observable<ResultadoImportacion> {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post<ResultadoImportacion>(
      `/api/canales/${canalId}/publicaciones/importar`,
      datos,
    );
  }
}
