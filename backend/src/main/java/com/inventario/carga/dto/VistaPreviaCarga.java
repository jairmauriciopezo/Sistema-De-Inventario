package com.inventario.carga.dto;

import java.util.List;

/**
 * US-01: shown before anything is saved, with the totals and the list of
 * problems found.
 *
 * <p>Errors block the import; warnings do not. US-02 is explicit that two SKUs
 * sharing a UPC is a warning, because rule 10 expects that to happen.
 */
public record VistaPreviaCarga(
        int totalProductos,
        int totalSkus,
        int totalFilas,
        List<ProblemaCarga> errores,
        List<ProblemaCarga> advertencias) {

    public boolean puedeGuardar() {
        return errores.isEmpty();
    }
}
