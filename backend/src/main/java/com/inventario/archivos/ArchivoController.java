package com.inventario.archivos;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.http.HttpServletRequest;

import java.time.Duration;

/**
 * Serves the stored files. Authenticated like everything else under /api: the
 * catalogue is not public, and the browser sends the session cookie with an
 * &lt;img&gt; request just as it does with any other.
 *
 * <p>Two prefixes on purpose. The photo URLs of US-03 are already written into
 * producto rows as {@code /api/imagenes/...}, so that path stays; the scanned
 * documents of US-11 are not images and get an honest name of their own.
 */
@RestController
@RequestMapping({"/api/imagenes", "/api/archivos"})
public class ArchivoController {

    private final AlmacenDeArchivos almacen;

    public ArchivoController(AlmacenDeArchivos almacen) {
        this.almacen = almacen;
    }

    @GetMapping("/**")
    public ResponseEntity<byte[]> ver(HttpServletRequest peticion) {
        String ruta = (String) peticion.getAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        // Whichever prefix was used, the key is what follows it.
        String clave = ruta.replaceFirst("^/api/(imagenes|archivos)/", "");

        return almacen.leer(clave)
                .map(contenido -> ResponseEntity.ok()
                        // The key carries the size, and a new photo gets a new
                        // key, so the bytes behind one key never change.
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                        .contentType(MediaType.parseMediaType(
                                almacen.tipoDe(clave).orElse("application/octet-stream")))
                        .body(contenido))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
