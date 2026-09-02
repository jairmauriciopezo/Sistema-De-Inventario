package com.inventario.envio.dto;

import com.inventario.envio.Envio;
import com.inventario.envio.EsperaDeReintento;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * US-22: one line of the panel.
 *
 * <p>It names the SKU and the channel because "3 fallidos" is not something a
 * person can act on, and carries the attempt count so the reader can tell a
 * message that is still trying from one that gave up.
 */
public record EnvioResponse(
        UUID id,
        UUID skuId,
        String sku,
        String producto,
        String variante,
        String canal,
        String skuExterno,
        Integer cantidadAnterior,
        int cantidad,
        String estado,
        int intentos,
        int intentosMaximos,
        String ultimoError,
        OffsetDateTime enviadoEn,
        OffsetDateTime proximoIntentoEn) {

    public static EnvioResponse de(Envio envio) {
        var publicacion = envio.getPublicacion();
        var sku = publicacion.getSku();
        return new EnvioResponse(
                envio.getId(),
                sku.getId(),
                sku.getSku(),
                sku.getProducto().getNombre(),
                sku.getVarianteValor(),
                publicacion.getCanal().getNombre(),
                publicacion.getSkuExterno(),
                envio.getCantidadAnterior(),
                envio.getCantidad(),
                envio.getEstado().name(),
                envio.getIntentos(),
                EsperaDeReintento.INTENTOS,
                envio.getUltimoError(),
                envio.getEnviadoEn(),
                envio.getProximoIntentoEn());
    }
}
