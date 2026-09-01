export type TipoDocumento = 'GUIA' | 'FACTURA' | 'BOLETA';
export type EstadoDocumento = 'BORRADOR' | 'CONFIRMADO' | 'ANULADO';

export interface Proveedor {
  id: string;
  razonSocial: string;
  ruc: string;
  activo: boolean;
  /** US-14: con documentos solo se puede desactivar. */
  tieneDocumentos: boolean;
}

export interface GuardarProveedor {
  razonSocial: string;
  ruc: string;
  activo: boolean;
}

export interface LineaDoc {
  id: string;
  numeroLinea: number;
  skuId: string | null;
  sku: string | null;
  producto: string | null;
  codigoProveedor: string | null;
  descripcionOriginal: string | null;
  cantidad: number;
  costoUnitario: number;
  subtotal: number;
}

export interface Documento {
  id: string;
  proveedorId: string;
  proveedor: string;
  tipoDocumento: TipoDocumento;
  numero: string;
  fechaEmision: string;
  estado: EstadoDocumento;
  archivoUrl: string | null;
  confirmadoEn: string | null;
  total: number | null;
  /** US-12 se negará a confirmar mientras alguna línea no tenga SKU. */
  lineasSinSku: number;
  lineas: LineaDoc[];
}

export interface GuardarLinea {
  skuId: string | null;
  codigoProveedor?: string | null;
  descripcionOriginal?: string | null;
  cantidad: number;
  costoUnitario: number;
}

export interface GuardarDocumento {
  proveedorId: string;
  tipoDocumento: TipoDocumento;
  numero: string;
  fechaEmision: string;
  lineas: GuardarLinea[];
}

/** Fila plana para elegir un SKU en una línea. */
export interface SkuBusqueda {
  id: string;
  sku: string;
  upc: string | null;
  producto: string;
  variante: string | null;
  activo: boolean;
}

const NOMBRES_DE_TIPO: Record<TipoDocumento, string> = {
  GUIA: 'Guía',
  FACTURA: 'Factura',
  BOLETA: 'Boleta',
};

const NOMBRES_DE_ESTADO: Record<EstadoDocumento, string> = {
  BORRADOR: 'Borrador',
  CONFIRMADO: 'Confirmado',
  ANULADO: 'Anulado',
};

/** Los códigos viajan en mayúsculas; al operador se le muestra el nombre. */
export function nombreDeTipo(tipo: string): string {
  return NOMBRES_DE_TIPO[tipo as TipoDocumento] ?? tipo;
}

export function nombreDeEstado(estado: string): string {
  return NOMBRES_DE_ESTADO[estado as EstadoDocumento] ?? estado;
}
