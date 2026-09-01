package com.inventario.prestamo.dto;

import com.inventario.prestamo.Tercero;

import java.util.UUID;

public record TerceroResponse(
        UUID id,
        String nombre,
        String documentoIdentidad,
        String telefono,
        boolean activo) {

    public static TerceroResponse de(Tercero tercero) {
        return new TerceroResponse(
                tercero.getId(), tercero.getNombre(), tercero.getDocumentoIdentidad(),
                tercero.getTelefono(), tercero.isActivo());
    }
}
