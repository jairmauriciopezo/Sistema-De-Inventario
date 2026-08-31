package com.inventario.carga.dto;

import java.util.List;

/**
 * US-02: "cada error indica el numero de fila y la columna afectada".
 *
 * <p>{@code filas} is a list because the interesting problems involve more than
 * one row -- a repeated SKU, a shared UPC -- and naming only one of them leaves
 * the person hunting for the other.
 */
public record ProblemaCarga(List<Integer> filas, String columna, String mensaje) {

    public static ProblemaCarga en(int fila, String columna, String mensaje) {
        return new ProblemaCarga(List.of(fila), columna, mensaje);
    }

    public static ProblemaCarga en(List<Integer> filas, String columna, String mensaje) {
        return new ProblemaCarga(filas, columna, mensaje);
    }
}
