export interface Sku {
  id: string;
  sku: string;
  upc: string | null;
  varianteNombre: string | null;
  varianteValor: string | null;
  activo: boolean;
}

export interface Producto {
  id: string;
  codigo: string;
  nombre: string;
  marca: string | null;
  activo: boolean;
  skus: Sku[];
}

export interface CrearSku {
  sku: string;
  upc?: string | null;
  varianteNombre?: string | null;
  varianteValor?: string | null;
}

export interface CrearProducto {
  codigo: string;
  nombre: string;
  marca?: string | null;
  skus: CrearSku[];
}

export interface ActualizarProducto {
  nombre: string;
  marca?: string | null;
  activo: boolean;
}

/** Shape of the error body the backend sends; safe to show verbatim. */
export interface ErrorApi {
  mensaje: string;
  campos: { campo: string; mensaje: string }[];
}
