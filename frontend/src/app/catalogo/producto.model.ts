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

export interface ResultadoAjuste {
  stockAnterior: number;
  cantidadContada: number;
  diferencia: number;
  stockResultante: number;
  /** Null cuando lo contado coincidía: US-08 no genera movimiento entonces. */
  movimiento: Movimiento | null;
}

export interface ProgresoConteo {
  contados: number;
  pendientes: number;
}

/** Shape of the error body the backend sends; safe to show verbatim. */
export interface ErrorApi {
  mensaje: string;
  campos: { campo: string; mensaje: string }[];
}

export interface CanalPrecio {
  canal: string;
  nombre: string;
  precio: number | null;
  skuExterno: string | null;
  canalActivo: boolean;
  /** US-25. */
  comisionPorcentaje: number | null;
  comision: number | null;
  costoPromedio: number | null;
  /** precio − comisión − costo. Null si falta el precio o el costo. */
  margen: number | null;
}

export interface SkuDetalle extends Sku {
  /** SUM(movimiento.cantidad): calculado, nunca almacenado. */
  stock: number;
  costoPromedio: number | null;
  /**
   * US-09: si ya tiene inventario inicial vivo. El stock no lo dice — un
   * estante vacío contado también es cero.
   */
  contado: boolean;
  canales: CanalPrecio[];
}

export interface ProductoDetalle {
  id: string;
  codigo: string;
  nombre: string;
  marca: string | null;
  activo: boolean;
  /** Llega con US-03. */
  fotoUrl: string | null;
  stockTotal: number;
  skus: SkuDetalle[];
}

export interface Movimiento {
  id: string;
  tipo: string;
  cantidad: number;
  ocurridoEn: string;
  canalOrigen: string;
  motivo: string | null;
  referencia: string | null;
  costoUnitario: number | null;
  costoPromedioResultante: number | null;
  usuario: string;
  /**
   * US-36: el stock con el que este movimiento dejó el estante. Se calcula
   * sobre el historial completo, así que filtrar no lo cambia.
   */
  saldoResultante: number | null;
  /** Derivado: existe una fila inversa que lo apunta. */
  anulado: boolean;
  anulaA: string | null;
}

/** US-36: por qué recortar el historial. Todo opcional. */
export interface FiltroHistorial {
  desde: string | null;
  hasta: string | null;
  tipo: string | null;
  canal: string | null;
}
