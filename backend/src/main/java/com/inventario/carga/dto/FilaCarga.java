package com.inventario.carga.dto;

import java.util.Map;

/**
 * One row of the spreadsheet, already trimmed.
 *
 * <p>{@code numeroFila} is the number the person sees in Excel (1-based, header
 * included), because every error of US-02 has to point at a row they can find.
 */
public record FilaCarga(
        int numeroFila,
        String productoCodigo,
        String nombre,
        String marca,
        String sku,
        String upc,
        String varianteNombre,
        String varianteValor,
        String fotoArchivo,
        /** By canal codigo; only the channels this row put a price on. */
        Map<String, String> precios) {

    public boolean esVariante() {
        return varianteValor != null && !varianteValor.isBlank();
    }

    public boolean estaVacia() {
        return productoCodigo == null && nombre == null && sku == null;
    }
}
