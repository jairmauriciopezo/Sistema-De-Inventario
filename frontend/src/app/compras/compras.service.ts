import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Documento,
  GuardarDocumento,
  GuardarProveedor,
  Mapeo,
  Proveedor,
  ResultadoConfirmacion,
  SkuBusqueda,
} from './compras.model';

@Injectable({ providedIn: 'root' })
export class ComprasService {
  private readonly http = inject(HttpClient);

  // --- US-14: proveedores ---

  listarProveedores(): Observable<Proveedor[]> {
    return this.http.get<Proveedor[]>('/api/proveedores');
  }

  verProveedor(id: string): Observable<Proveedor> {
    return this.http.get<Proveedor>(`/api/proveedores/${id}`);
  }

  crearProveedor(datos: GuardarProveedor): Observable<Proveedor> {
    return this.http.post<Proveedor>('/api/proveedores', datos);
  }

  actualizarProveedor(
    id: string,
    datos: GuardarProveedor,
  ): Observable<Proveedor> {
    return this.http.put<Proveedor>(`/api/proveedores/${id}`, datos);
  }

  eliminarProveedor(id: string): Observable<void> {
    return this.http.delete<void>(`/api/proveedores/${id}`);
  }

  /** US-14: el historial de documentos de un proveedor. */
  documentosDe(proveedorId: string): Observable<Documento[]> {
    return this.http.get<Documento[]>(
      `/api/proveedores/${proveedorId}/documentos`,
    );
  }

  // --- US-11: documentos ---

  listarDocumentos(): Observable<Documento[]> {
    return this.http.get<Documento[]>('/api/documentos');
  }

  verDocumento(id: string): Observable<Documento> {
    return this.http.get<Documento>(`/api/documentos/${id}`);
  }

  crearDocumento(datos: GuardarDocumento): Observable<Documento> {
    return this.http.post<Documento>('/api/documentos', datos);
  }

  actualizarDocumento(
    id: string,
    datos: GuardarDocumento,
  ): Observable<Documento> {
    return this.http.put<Documento>(`/api/documentos/${id}`, datos);
  }

  eliminarDocumento(id: string): Observable<void> {
    return this.http.delete<void>(`/api/documentos/${id}`);
  }

  /** US-11: el escaneado de la guía o factura. */
  adjuntar(id: string, archivo: File): Observable<Documento> {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post<Documento>(`/api/documentos/${id}/archivo`, datos);
  }

  // --- US-12: confirmar y anular ---

  /** US-12: recién aquí la mercadería entra al inventario. */
  confirmar(id: string): Observable<ResultadoConfirmacion> {
    return this.http.post<ResultadoConfirmacion>(
      `/api/documentos/${id}/confirmar`,
      {},
    );
  }

  anularDocumento(
    id: string,
    motivo: string,
  ): Observable<ResultadoConfirmacion> {
    return this.http.post<ResultadoConfirmacion>(
      `/api/documentos/${id}/anular`,
      { motivo },
    );
  }

  // --- US-13: memoria de códigos de proveedor ---

  codigosDe(proveedorId: string): Observable<Mapeo[]> {
    return this.http.get<Mapeo[]>(`/api/proveedores/${proveedorId}/codigos`);
  }

  /** US-13: la corrección reemplaza la relación anterior. */
  guardarCodigo(
    proveedorId: string,
    codigoProveedor: string,
    skuId: string,
  ): Observable<Mapeo> {
    return this.http.put<Mapeo>(`/api/proveedores/${proveedorId}/codigos`, {
      codigoProveedor,
      skuId,
    });
  }

  eliminarCodigo(proveedorId: string, mapeoId: string): Observable<void> {
    return this.http.delete<void>(
      `/api/proveedores/${proveedorId}/codigos/${mapeoId}`,
    );
  }

  buscarSkus(texto: string): Observable<SkuBusqueda[]> {
    const opciones = texto.trim() ? { params: { q: texto.trim() } } : {};
    return this.http.get<SkuBusqueda[]>('/api/skus', opciones);
  }
}
