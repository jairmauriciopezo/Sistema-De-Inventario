package com.inventario.catalogo.dto;

import com.inventario.catalogo.Producto;

import java.util.List;
import java.util.Comparator;
import java.util.UUID;

public record ProductoResponse(
        UUID id,
        String codigo,
        String nombre,
        String marca,
        boolean activo,
        List<SkuResponse> skus) {

    public static ProductoResponse de(Producto producto) {
        List<SkuResponse> skus = producto.getSkus().stream()
                .sorted(Comparator.comparing(s -> s.getVarianteValor() == null ? "" : s.getVarianteValor()))
                .map(SkuResponse::de)
                .toList();

        return new ProductoResponse(producto.getId(), producto.getCodigo(), producto.getNombre(),
                producto.getMarca(), producto.isActivo(), skus);
    }
}
