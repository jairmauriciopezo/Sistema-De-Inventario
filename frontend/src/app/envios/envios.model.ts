/** US-22: una línea de la cola hacia las plataformas. */
export interface Envio {
  id: string;
  skuId: string;
  sku: string;
  producto: string;
  variante: string | null;
  canal: string;
  skuExterno: string | null;
  cantidadAnterior: number | null;
  cantidad: number;
  estado: 'PENDIENTE' | 'ENVIADO' | 'FALLIDO';
  intentos: number;
  intentosMaximos: number;
  ultimoError: string | null;
  enviadoEn: string | null;
  proximoIntentoEn: string;
}

export interface ResumenDeEnvios {
  pendientes: number;
  fallidos: number;
  fallados: Envio[];
  enCola: Envio[];
}

export interface ResultadoReenvio {
  envios: number;
  mensaje: string;
}
