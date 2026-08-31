package com.inventario.imagenes;

import java.util.Optional;

/**
 * Where the catalogue photos live.
 *
 * <p>An interface and not a direct call to the filesystem because CLAUDE.md
 * targets S3-compatible object storage (Cloudflare R2) and the project runs on
 * disk for now. Everything above this line works in terms of a key and a URL,
 * so swapping the implementation moves no business logic.
 */
public interface AlmacenDeImagenes {

    /**
     * @param clave stable path-like identifier, e.g. {@code productos/P001/1000.jpg}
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
