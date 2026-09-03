package com.inventario.catalogo.dto;

import com.inventario.movimiento.CanalOrigen;
import com.inventario.movimiento.TipoMovimiento;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * US-36: "se puede filtrar por rango de fechas, tipo de movimiento y canal".
 *
 * <p>Las fechas llegan como días, no como instantes, porque quien busca piensa
 * en "del 1 al 15 de marzo". Se resuelven en la zona del negocio: un movimiento
 * de las 9 de la noche del 15 en Lima pertenece al 15, aunque en UTC ya sea 16.
 */
public record FiltroHistorial(
        LocalDate desde,
        LocalDate hasta,
        TipoMovimiento tipo,
        CanalOrigen canal) {

    /** CLAUDE.md: la zona horaria del negocio. */
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    public static FiltroHistorial vacio() {
        return new FiltroHistorial(null, null, null, null);
    }

    public boolean filtraAlgo() {
        return desde != null || hasta != null || tipo != null || canal != null;
    }

    /** El primer instante del día "desde", o null si no se acotó. */
    public OffsetDateTime desdeInstante() {
        return desde == null ? null : desde.atStartOfDay(LIMA).toOffsetDateTime();
    }

    /**
     * El primer instante del día SIGUIENTE a "hasta". Comparar con "menor que"
     * incluye el día entero; usar el final del día deja fuera lo ocurrido en el
     * último segundo.
     */
    public OffsetDateTime hastaInstante() {
        return hasta == null ? null : hasta.plusDays(1).atStartOfDay(LIMA).toOffsetDateTime();
    }
}
