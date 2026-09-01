package com.inventario.publicacion.dto;

import java.util.List;

/**
 * US-24: cómo quedó cada canal editado y qué habría que enviarle.
 *
 * <p>El criterio pide "el resultado de cada uno". El envío real es US-21 y
 * todavía no existe, así que lo que se devuelve es lo que se enviaría: inventar
 * un "enviado con éxito" que nunca ocurrió sería peor que decir la verdad.
 */
public record ResultadoEdicionRapida(
        List<PublicacionResponse> canales,
        List<CambioDePublicacion> porEnviar) {
}
