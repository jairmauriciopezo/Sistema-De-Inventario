package com.inventario.compras.dto;

import com.inventario.compras.Documento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record DocumentoResponse(
        UUID id,
        UUID proveedorId,
        String proveedor,
        String tipoDocumento,
        String numero,
        LocalDate fechaEmision,
        String estado,
        String archivoUrl,
        OffsetDateTime confirmadoEn,
        BigDecimal total,
        /** US-12 refuses to confirm while any line has no SKU. */
        int lineasSinSku,
        List<LineaResponse> lineas) {

    public static DocumentoResponse de(Documento documento) {
        List<LineaResponse> lineas = documento.getLineas().stream()
                .sorted(Comparator.comparing(l -> l.getNumeroLinea() == null ? 0 : l.getNumeroLinea()))
                .map(LineaResponse::de)
                .toList();

        BigDecimal total = lineas.stream()
                .map(LineaResponse::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new DocumentoResponse(
                documento.getId(),
                documento.getProveedor().getId(),
                documento.getProveedor().getRazonSocial(),
                documento.getTipoDocumento().name(),
                documento.getNumero(),
                documento.getFechaEmision(),
                documento.getEstado().name(),
                documento.getArchivoUrl(),
                documento.getConfirmadoEn(),
                total,
                (int) lineas.stream().filter(l -> l.skuId() == null).count(),
                lineas);
    }

    /**
     * For listings, where the lines are not needed but the amount is: the total
     * comes aggregated from the database, since the lines are not loaded.
     */
    public static DocumentoResponse resumen(Documento documento, BigDecimal total) {
        return new DocumentoResponse(
                documento.getId(),
                documento.getProveedor().getId(),
                documento.getProveedor().getRazonSocial(),
                documento.getTipoDocumento().name(),
                documento.getNumero(),
                documento.getFechaEmision(),
                documento.getEstado().name(),
                documento.getArchivoUrl(),
                documento.getConfirmadoEn(),
                total, 0, List.of());
    }
}
