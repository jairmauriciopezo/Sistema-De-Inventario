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
  ProgresoConteo,
  ResultadoAjuste,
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

  /** US-09: el inventario inicial de un SKU, con su propia fecha. */
  registrarInventarioInicial(
    skuId: string,
    cantidad: number,
    costoUnitario: number | null,
    ocurridoEn: string | null,
  ): Observable<Movimiento> {
    return this.http.post<Movimiento>(`/api/skus/${skuId}/inventario-inicial`, {
      cantidad,
      // US-10: lo que entra tiene que decir cuánto costó. Un estante contado
      // vacío no tiene nada que valorizar.
      costoUnitario,
      ocurridoEn,
    });
  }

  /**
   * US-08: se manda lo contado, nunca la diferencia. El backend la calcula
   * contra el stock del momento, que pudo cambiar mientras se contaba.
   */
  ajustarPorConteo(
    skuId: string,
    cantidadContada: number,
    motivo: string,
    costoUnitario: number | null,
  ): Observable<ResultadoAjuste> {
    return this.http.post<ResultadoAjuste>(`/api/skus/${skuId}/ajuste-conteo`, {
      cantidadContada,
      motivo,
      // US-10: solo hace falta si sobra mercadería, y eso lo decide el backend
      // contra el stock del momento. Se manda siempre que la pantalla lo tenga.
      costoUnitario,
    });
  }

  /** US-07: el movimiento inverso enlazado al original. Nunca borra. */
  anular(movimientoId: string, motivo: string): Observable<Movimiento> {
    return this.http.post<Movimiento>(
      `/api/movimientos/${movimientoId}/anular`,
      { motivo },
    );
  }

  /** US-09: cuántos SKUs ya se contaron y cuántos siguen pendientes. */
  progresoDelConteo(): Observable<ProgresoConteo> {
    return this.http.get<ProgresoConteo>('/api/inventario-inicial/progreso');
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
