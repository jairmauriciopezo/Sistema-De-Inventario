package com.inventario.compras.dto;

import com.inventario.compras.TipoDocumento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** US-11: proveedor, número, fecha y líneas de detalle. */
public record GuardarDocumentoRequest(
        @NotNull(message = "Elige el proveedor")
        UUID proveedorId,

        @NotNull(message = "Elige el tipo de documento")
        TipoDocumento tipoDocumento,

        @NotBlank(message = "El número del documento es obligatorio")
        @Size(max = 60, message = "El número no puede pasar de 60 caracteres")
        String numero,

        @NotNull(message = "Indica la fecha de emisión")
        LocalDate fechaEmision,

        // A draft may be saved with no lines yet; US-12 is what refuses to
        // confirm an empty document.
        @Valid
        List<GuardarLineaRequest> lineas) {
}
