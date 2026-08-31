package com.inventario.catalogo.dto;

import java.util.List;
import java.util.UUID;

/** US-04: everything the ficha shows about one producto. */
public record ProductoDetalleResponse(
        UUID id,
        String codigo,
        String nombre,
        String marca,
        boolean activo,
        /** Filled by US-03; null until the image upload story lands. */
        String fotoUrl,
        long stockTotal,
        List<SkuDetalleResponse> skus) {
}
