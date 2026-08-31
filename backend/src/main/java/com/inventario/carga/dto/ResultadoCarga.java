package com.inventario.carga.dto;

/** What a successful import saved. Every SKU lands with stock zero (US-01). */
public record ResultadoCarga(int productosCreados, int skusCreados, int fotosAsociadas) {
}
