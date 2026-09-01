import { CambioDePublicacion } from '../compras/compras.model';

export type TipoCierre = 'DEVOLUCION_MISMO' | 'ENTREGA_OTRO' | 'PAGO_EFECTIVO';
export type DestinoDevolucion = 'VENDIBLE' | 'MERMA';

export interface Tercero {
  id: string;
  nombre: string;
  documentoIdentidad: string | null;
  telefono: string | null;
  activo: boolean;
}

export interface GuardarTercero {
  nombre: string;
  documentoIdentidad?: string | null;
  telefono?: string | null;
}

export interface Cierre {
  id: string;
  tipoCierre: TipoCierre;
  cantidad: number;
  destino: DestinoDevolucion | null;
  skuRecibido: string | null;
  costoRecibido: number | null;
  montoPagado: number | null;
  creadoEn: string;
}

export interface Prestamo {
  id: string;
  terceroId: string;
  tercero: string;
  skuId: string;
  sku: string;
  producto: string;
  variante: string | null;
  cantidad: number;
  /** Calculado: cantidad menos la suma de los cierres. Cero es cerrado. */
  pendiente: number;
  diasTranscurridos: number;
  valorPendiente: number | null;
  creadoEn: string;
  cierres: Cierre[];
}

export interface RegistrarPrestamo {
  terceroId?: string | null;
  terceroNuevo?: GuardarTercero | null;
  skuId: string;
  cantidad: number;
}

export interface CerrarPrestamo {
  tipoCierre: TipoCierre;
  cantidad: number;
  destino?: DestinoDevolucion | null;
  skuRecibidoId?: string | null;
  costoRecibido?: number | null;
  montoPagado?: number | null;
}

export interface ResultadoPrestamo {
  prestamo: Prestamo;
  publicacion: CambioDePublicacion[];
}

export interface EstadoDeCuenta {
  tercero: Tercero;
  prestamos: Prestamo[];
  unidadesPendientes: number;
  valorPendiente: number | null;
  unidadesDevueltasEnProducto: number;
  unidadesPagadasEnEfectivo: number;
  totalPagadoEnEfectivo: number | null;
}

const NOMBRES_DE_CIERRE: Record<string, string> = {
  DEVOLUCION_MISMO: 'Devolvió el mismo producto',
  ENTREGA_OTRO: 'Entregó otro producto a cambio',
  PAGO_EFECTIVO: 'Pagó en efectivo',
};

export function nombreDeCierre(tipo: string): string {
  return NOMBRES_DE_CIERRE[tipo] ?? tipo;
}

export function nombreDeDestino(destino: string | null): string | null {
  if (destino === null) {
    return null;
  }
  return destino === 'VENDIBLE' ? 'volvió como vendible' : 'volvió como merma';
}
