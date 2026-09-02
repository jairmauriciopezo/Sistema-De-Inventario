package com.inventario.envio.dto;

import java.util.List;

/**
 * US-22: "el panel muestra la cantidad de envíos pendientes y fallidos".
 *
 * <p>Los conteos son de toda la cola; las listas vienen recortadas, porque un
 * panel que descarga mil filas para mostrar un número no lo abre nadie dos
 * veces.
 */
public record ResumenDeEnvios(
        long pendientes,
        long fallidos,
        List<EnvioResponse> fallados,
        List<EnvioResponse> enCola) {
}
