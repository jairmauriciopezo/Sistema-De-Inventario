import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ActualizarProducto,
  CrearProducto,
  CrearSku,
  Producto,
  Sku,
} from './producto.model';

@Injectable({ providedIn: 'root' })
export class ProductoService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/productos';

  listar(): Observable<Producto[]> {
    return this.http.get<Producto[]>(this.base);
  }

  ver(id: string): Observable<Producto> {
    return this.http.get<Producto>(`${this.base}/${id}`);
  }

  crear(producto: CrearProducto): Observable<Producto> {
    return this.http.post<Producto>(this.base, producto);
  }

  actualizar(id: string, cambios: ActualizarProducto): Observable<Producto> {
    return this.http.put<Producto>(`${this.base}/${id}`, cambios);
  }

  agregarSku(id: string, sku: CrearSku): Observable<Sku> {
    return this.http.post<Sku>(`${this.base}/${id}/skus`, sku);
  }

  desactivar(id: string): Observable<Producto> {
    return this.http.post<Producto>(`${this.base}/${id}/desactivar`, {});
  }

  activar(id: string): Observable<Producto> {
    return this.http.post<Producto>(`${this.base}/${id}/activar`, {});
  }

  eliminar(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}
