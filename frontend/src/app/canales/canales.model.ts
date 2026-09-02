import { CambioDePublicacion } from '../compras/compras.model';

export interface Canal {
  id: string;
  codigo: string;
  nombre: string;
  /** US-20: se aplica a los SKUs sin tope propio. Null es «sin tope». */
  topePorDefecto: number | null;
  comisionPorcentaje: number;
  activo: boolean;
  skusPublicados: number;
  /** US-23: los que no se sincronizan porque les falta el código externo. */
  skusSinCodigo: number;
}

export interface GuardarCanal {
  topePorDefecto: number | null;
  comisionPorcentaje: number;
  activo: boolean;
}

export interface Publicacion {
  id: string | null;
  skuId: string;
  sku: string;
  producto: string;
  variante: string | null;
  canalId: string;
  canal: string;
  canalCodigo: string;
  canalActivo: boolean;
  /** El tope propio del SKU. Null = hereda el del canal. */
  tope: number | null;
  topeEfectivo: number | null;
  reserva: number;
  precio: number | null;
  skuExterno: string | null;
  stock: number;
  /** Regla 4: min(tope, stock − reserva). Calculado, nunca guardado. */
  cantidadPublicada: number;
  ultimaCantidadEnviada: number | null;
  sincronizable: boolean;
  /** US-25. */
  comisionPorcentaje: number | null;
  comision: number | null;
  costoPromedio: number | null;
  /** precio − comisión − costo. Null si falta el precio o el costo. */
  margen: number | null;
}

/** US-24: un canal tocado en la pantalla de edición rápida. */
export interface CanalEditado {
  canalId: string;
  cantidad: number | null;
  precio: number | null;
}

export interface GuardarCanales {
  canales: CanalEditado[];
  /** Regla 4: publicar más que el stock exige decirlo a propósito. */
  confirmaSobreStock: boolean;
}

export interface ResultadoEdicionRapida {
  canales: Publicacion[];
  /** Lo que se le debe a cada canal, ya en cola. Lo envía el trabajador de US-21. */
  porEnviar: CambioDePublicacion[];
}

export interface GuardarPublicacion {
  tope?: number | null;
  reserva?: number | null;
  precio?: number | null;
  skuExterno?: string | null;
  activo?: boolean | null;
}

export interface FilaImportada {
  fila: number;
  codigoExterno: string | null;
  upc: string | null;
  skus: string[];
}

export interface ResultadoImportacion {
  asignados: number;
  /** Regla 10: un UPC puede caer en varias variantes; esas no se asignan solas. */
  ambiguos: FilaImportada[];
  sinPareja: FilaImportada[];
}
