export interface ProblemaCarga {
  /** Vacío cuando el problema es de una imagen: el ZIP no tiene filas. */
  filas: number[];
  /** Una columna de la planilla, o el nombre del archivo cuando es una imagen. */
  columna: string;
  mensaje: string;
}

export interface VistaPreviaCarga {
  totalProductos: number;
  totalSkus: number;
  totalFilas: number;
  errores: ProblemaCarga[];
  advertencias: ProblemaCarga[];
}

export interface ResultadoCarga {
  productosCreados: number;
  skusCreados: number;
  fotosAsociadas: number;
}
