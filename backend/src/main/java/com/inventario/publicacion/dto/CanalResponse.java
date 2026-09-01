package com.inventario.publicacion.dto;

import com.inventario.publicacion.Canal;

import java.math.BigDecimal;
import java.util.UUID;

/** US-20 y US-25: la configuración de un canal. */
public record CanalResponse(
        UUID id,
        String codigo,
        String nombre,
        /** US-20: se aplica a los SKUs sin tope propio. Null es "sin tope". */
        Integer topePorDefecto,
        /** US-25: lo que cobra la plataforma. */
        BigDecimal comisionPorcentaje,
        boolean activo,
        /** Cuántos SKUs tienen publicación en este canal. */
        long skusPublicados,
        /** US-23: los que no se sincronizan porque les falta el código externo. */
        long skusSinCodigo) {

    public static CanalResponse de(Canal canal, long publicados, long sinCodigo) {
        return new CanalResponse(
                canal.getId(), canal.getCodigo(), canal.getNombre(),
                canal.getTopePorDefecto(), canal.getComisionPorcentaje(), canal.isActivo(),
                publicados, sinCodigo);
    }
}
