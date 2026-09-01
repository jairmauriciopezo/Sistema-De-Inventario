package com.inventario.compras.dto;

import com.inventario.compras.Proveedor;

import java.util.UUID;

public record ProveedorResponse(
        UUID id,
        String razonSocial,
        String ruc,
        boolean activo,
        /** US-14: a supplier with documents may only be deactivated. */
        boolean tieneDocumentos) {

    public static ProveedorResponse de(Proveedor proveedor, boolean tieneDocumentos) {
        return new ProveedorResponse(proveedor.getId(), proveedor.getRazonSocial(),
                proveedor.getRuc(), proveedor.isActivo(), tieneDocumentos);
    }
}
