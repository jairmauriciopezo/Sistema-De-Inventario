package com.inventario.archivos;

import java.util.Optional;

/**
 * Where the files the system keeps live: the catalogue photos of US-03 and the
 * scanned supplier documents of US-11.
 *
 * <p>An interface and not a direct call to the filesystem because CLAUDE.md
 * targets S3-compatible object storage (Cloudflare R2) and the project runs on
 * disk for now. Everything above this line works in terms of a key and a URL,
 * so swapping the implementation moves no business logic.
 */
public interface AlmacenDeArchivos {

    /**
     * @param clave stable path-like identifier, e.g.
     *              {@code productos/p001/1000.jpg} or {@code documentos/<id>/guia.pdf}
     * @return the URL the frontend uses to fetch it back
     */
    String guardar(String clave, byte[] contenido, String tipoContenido);

    Optional<byte[]> leer(String clave);

    /** The content type stored alongside the bytes, for serving them back. */
    Optional<String> tipoDe(String clave);

    void borrar(String clave);

    /** The URL for a key already stored, without reading its bytes. */
    String urlDe(String clave);
}
