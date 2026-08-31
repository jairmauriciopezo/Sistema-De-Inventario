import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ActualizarProducto,
  CrearProducto,
  CrearSku,
  Movimiento,
  Producto,
  ProductoDetalle,
  Sku,
} from './producto.model';

@Injectable({ providedIn: 'root' })
export class ProductoService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/productos';

  /** US-04: sin texto es el listado; con texto, la busqueda. */
  listar(texto?: string): Observable<Producto[]> {
    const opciones = texto?.trim() ? { params: { q: texto.trim() } } : {};
    return this.http.get<Producto[]>(this.base, opciones);
  }

  /** US-04: la ficha, con stock, costo promedio y precio por canal. */
  detalle(id: string): Observable<ProductoDetalle> {
    return this.http.get<ProductoDetalle>(`${this.base}/${id}/detalle`);
  }

  /** US-04: el historial completo de movimientos de un SKU. */
  historial(skuId: string): Observable<Movimiento[]> {
    return this.http.get<Movimiento[]>(`/api/skus/${skuId}/movimientos`);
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
