package com.inventario.prestamo.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * US-19: todo lo pendiente con una persona o tienda, de una sola vez.
 */
public record EstadoDeCuentaResponse(
        TerceroResponse tercero,
        List<PrestamoResponse> prestamos,
        /** Unidades que siguen afuera, sumadas. */
        int unidadesPendientes,
        /** Esas unidades valorizadas al costo promedio vigente de cada SKU. */
        BigDecimal valorPendiente,
        int unidadesDevueltasEnProducto,
        int unidadesPagadasEnEfectivo,
        BigDecimal totalPagadoEnEfectivo) {
}
