package com.inventario.catalogo.dto;

import java.math.BigDecimal;

/**
 * US-04 y US-25: lo que pasa con este SKU en cada canal.
 *
 * <p>Aparecen todos los canales configurados aunque el SKU no tenga todavía su
 * fila de publicacion: US-23 trata "sin código externo" como un estado real y
 * reportable, y esconder el canal lo escondería.
 */
public record CanalPrecioResponse(
        String canal,
        String nombre,
        BigDecimal precio,
        String skuExterno,
        boolean canalActivo,
        /** US-25: lo que cobra la plataforma. */
        BigDecimal comisionPorcentaje,
        /** Lo que la plataforma se queda de este precio. */
        BigDecimal comision,
        BigDecimal costoPromedio,
        /** precio - comisión - costo. Null si falta el precio o el costo. */
        BigDecimal margen) {
}
