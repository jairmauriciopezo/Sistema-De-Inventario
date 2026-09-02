package com.inventario.envio.dto;

/** US-22: qué hizo el forzado, para poder decirlo en pantalla. */
public record ResultadoReenvio(int envios, String mensaje) {
}
