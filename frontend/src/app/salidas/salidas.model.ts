import { CambioDePublicacion } from '../compras/compras.model';
import { Movimiento } from '../catalogo/producto.model';

/** US-15: los motivos son tipos de movimiento, no una columna aparte. */
export type MotivoDeSalida =
  | 'SALIDA_VENTA_PRESENCIAL'
  | 'SALIDA_PRESTAMO'
  | 'SALIDA_MERMA'
  | 'SALIDA_USO_INTERNO';

export interface OpcionDeMotivo {
  tipo: MotivoDeSalida;
  nombre: string;
  /** US-17 abre el préstamo con su tercero; acá todavía no se puede. */
  disponible: boolean;
  ayuda?: string;
}

export const MOTIVOS_DE_SALIDA: OpcionDeMotivo[] = [
  {
    tipo: 'SALIDA_VENTA_PRESENCIAL',
    nombre: 'Venta presencial',
    disponible: true,
  },
  { tipo: 'SALIDA_MERMA', nombre: 'Merma o daño', disponible: true },
  { tipo: 'SALIDA_USO_INTERNO', nombre: 'Uso interno', disponible: true },
  {
    tipo: 'SALIDA_PRESTAMO',
    nombre: 'Préstamo a tercero',
    disponible: false,
    ayuda:
      'Se registra desde la pantalla de préstamos, eligiendo a quién se le presta.',
  },
];

export interface RegistrarSalida {
  tipo: MotivoDeSalida;
  cantidad: number;
  nota?: string | null;
  referencia?: string | null;
}

export interface ResultadoSalida {
  movimiento: Movimiento;
  stockResultante: number;
  publicacion: CambioDePublicacion[];
}

/** US-16: lo que la pantalla de venta muestra antes de confirmar. */
export interface SkuVenta {
  id: string;
  sku: string;
  upc: string | null;
  producto: string;
  marca: string | null;
  variante: string | null;
  fotoUrl: string | null;
  stock: number;
}

/** US-15: una fila del reporte, que cruza SKUs. */
export interface MovimientoDeReporte {
  id: string;
  skuId: string;
  sku: string;
  producto: string;
  variante: string | null;
  tipo: string;
  cantidad: number;
  ocurridoEn: string;
  canalOrigen: string;
  motivo: string | null;
  referencia: string | null;
  costoUnitario: number | null;
  usuario: string;
}

const NOMBRES_DE_TIPO: Record<string, string> = {
  INVENTARIO_INICIAL: 'Inventario inicial',
  AJUSTE_CONTEO: 'Ajuste por conteo',
  ENTRADA_COMPRA: 'Entrada por compra',
  ENTRADA_DEVOLUCION_PRESTAMO: 'Devolución de préstamo',
  SALIDA_VENTA_PRESENCIAL: 'Venta presencial',
  SALIDA_PRESTAMO: 'Préstamo',
  SALIDA_MERMA: 'Merma o daño',
  SALIDA_USO_INTERNO: 'Uso interno',
};

export function nombreDeMotivo(tipo: string): string {
  return NOMBRES_DE_TIPO[tipo] ?? tipo;
}

const NOMBRES_DE_ORIGEN: Record<string, string> = {
  INTERNO: 'Interno',
  PRESENCIAL: 'Mostrador',
  WEB: 'Página web',
  FALABELLA: 'Falabella',
  RIPLEY: 'Ripley',
};

/** Como el resto de la aplicación: el código viaja, el nombre se muestra. */
export function nombreDeOrigen(origen: string): string {
  return NOMBRES_DE_ORIGEN[origen] ?? origen;
}
