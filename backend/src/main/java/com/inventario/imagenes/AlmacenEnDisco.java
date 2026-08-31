package com.inventario.imagenes;

import com.inventario.common.ConflictoDeCatalogo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/**
 * Stores the photos on disk, behind a Docker volume.
 *
 * <p>The content type is derived from the extension rather than stored beside
 * the bytes: the only extensions that reach here are the two US-03 accepts, so
 * a sidecar file per image would be state to keep in sync for nothing.
 */
@Component
public class AlmacenEnDisco implements AlmacenDeImagenes {

    private final Path raiz;

    public AlmacenEnDisco(@Value("${inventario.imagenes.ruta}") String ruta) {
        this.raiz = Path.of(ruta).toAbsolutePath().normalize();
        try {
            Files.createDirectories(raiz);
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo crear el directorio de imagenes: " + raiz, ex);
        }
    }

    @Override
    public String guardar(String clave, byte[] contenido, String tipoContenido) {
        Path destino = resolver(clave);
        try {
            Files.createDirectories(destino.getParent());
            Files.write(destino, contenido);
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo guardar la imagen '" + clave + "'.");
        }
        return urlDe(clave);
    }

    @Override
    public Optional<byte[]> leer(String clave) {
        Path origen = resolver(clave);
        if (!Files.isRegularFile(origen)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(origen));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> tipoDe(String clave) {
        String minusculas = clave.toLowerCase(Locale.ROOT);
        if (minusculas.endsWith(".png")) {
            return Optional.of("image/png");
        }
        if (minusculas.endsWith(".jpg") || minusculas.endsWith(".jpeg")) {
            return Optional.of("image/jpeg");
        }
        return Optional.empty();
    }

    @Override
    public void borrar(String clave) {
        try {
            Files.deleteIfExists(resolver(clave));
        } catch (IOException ex) {
            // Deleting a photo that is already gone is not a failure.
        }
    }

    @Override
    public String urlDe(String clave) {
        return "/api/imagenes/" + clave;
    }

    /**
     * Refuses anything that would land outside the root. The keys are built by
     * this application today, but a key that ever reaches here from a file name
     * must not be able to walk up the tree.
     */
    private Path resolver(String clave) {
        Path destino = raiz.resolve(clave).normalize();
        if (!destino.startsWith(raiz)) {
            throw new ConflictoDeCatalogo("Ruta de imagen invalida.");
        }
        return destino;
    }
}
