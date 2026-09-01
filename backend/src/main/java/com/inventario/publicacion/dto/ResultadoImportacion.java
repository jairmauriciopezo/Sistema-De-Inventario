package com.inventario.publicacion.dto;

import java.util.List;

/**
 * US-23: el resultado de cruzar el catálogo exportado por la plataforma contra
 * el nuestro, por UPC.
 *
 * <p>Hay tres desenlaces y no dos. La regla 10 dice que el UPC está indexado
 * pero NO es único, así que un código de la plataforma puede caer sobre varias
 * variantes nuestras. Esos no se asignan solos: elegir uno al azar dejaría un
 * código apuntando al armazón equivocado, y nadie se enteraría hasta que se
 * vendiera el que no era.
 */
public record ResultadoImportacion(
        int asignados,
        List<FilaImportada> ambiguos,
        List<FilaImportada> sinPareja) {

    public record FilaImportada(
            int fila,
            String codigoExterno,
            String upc,
            /** Los SKUs que comparten ese UPC, cuando son más de uno. */
            List<String> skus) {
    }
}
