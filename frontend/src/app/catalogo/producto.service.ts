import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ActualizarProducto,
  CrearProducto,
  CrearSku,
  FiltroHistorial,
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

  /** US-04 y US-36: el historial de un SKU, con los filtros que se hayan puesto. */
  historial(skuId: string, filtro?: FiltroHistorial): Observable<Movimiento[]> {
    return this.http.get<Movimiento[]>(`/api/skus/${skuId}/movimientos`, {
      params: parametros(filtro),
    });
  }

  /**
   * US-36: la dirección del archivo, no el archivo.
   *
   * <p>La descarga la hace el navegador siguiendo un enlace, que lleva la
   * cookie de sesión y le deja elegir dónde guardar. Traerlo por XHR obligaría
   * a inventar un blob y un clic falso para lo mismo.
   */
  urlDeHistorialExcel(skuId: string, filtro?: FiltroHistorial): string {
    const consulta = parametros(filtro).toString();
    return `/api/skus/${skuId}/movimientos.xlsx${consulta ? '?' + consulta : ''}`;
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

/** Un filtro vacío no viaja: `?tipo=` no es lo mismo que no filtrar. */
function parametros(filtro?: FiltroHistorial): HttpParams {
  let params = new HttpParams();
  if (!filtro) {
    return params;
  }
  for (const [clave, valor] of Object.entries(filtro)) {
    if (valor) {
      params = params.set(clave, valor);
    }
  }
  return params;
}
