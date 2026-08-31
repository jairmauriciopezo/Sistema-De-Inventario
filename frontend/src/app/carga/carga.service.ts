import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ResultadoCarga, VistaPreviaCarga } from './carga.model';

@Injectable({ providedIn: 'root' })
export class CargaService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/catalogo/carga';

  private cuerpo(archivo: File, imagenes: File | null): FormData {
    const datos = new FormData();
    datos.append('archivo', archivo);
    if (imagenes) {
      datos.append('imagenes', imagenes);
    }
    return datos;
  }

  /** US-01: totales y problemas, antes de guardar nada. */
  vistaPrevia(archivo: File, imagenes: File | null): Observable<VistaPreviaCarga> {
    return this.http.post<VistaPreviaCarga>(`${this.base}/vista-previa`, this.cuerpo(archivo, imagenes));
  }

  /** US-01: todo o nada. */
  importar(archivo: File, imagenes: File | null): Observable<ResultadoCarga> {
    return this.http.post<ResultadoCarga>(this.base, this.cuerpo(archivo, imagenes));
  }

  urlPlantilla(): string {
    return `${this.base}/plantilla`;
  }
}
