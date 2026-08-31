package com.inventario.catalogo.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SkuDetalleResponse(
        UUID id,
        String sku,
        String upc,
        String varianteNombre,
        String varianteValor,
        boolean activo,
        /** SUM(movimiento.cantidad). Zero until a story that writes movements lands. */
        long stock,
        /** Null while the SKU has no movement carrying an average cost. */
        BigDecimal costoPromedio,
        List<CanalPrecioResponse> canales) {
}
