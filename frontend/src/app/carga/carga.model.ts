export interface ProblemaCarga {
  filas: number[];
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
}
