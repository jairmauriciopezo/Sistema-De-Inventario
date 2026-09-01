import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Documento,
  GuardarDocumento,
  GuardarProveedor,
  Proveedor,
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

  buscarSkus(texto: string): Observable<SkuBusqueda[]> {
    const opciones = texto.trim() ? { params: { q: texto.trim() } } : {};
    return this.http.get<SkuBusqueda[]>('/api/skus', opciones);
  }
}
