package com.inventario.imagenes;

import com.inventario.common.ConflictoDeCatalogo;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** US-03: turns one catalogue photo into the sizes the system serves. */
@Component
public class ProcesadorDeImagenes {

    /** US-03 rejects anything below this; the proposal asks the business for 1800x1800. */
    public static final int LADO_MINIMO = 1000;
    public static final int LADO_GRANDE = 1000;
    public static final int LADO_CHICO = 400;

    public record Medidas(int ancho, int alto) {
    }

    public Medidas medir(byte[] contenido) {
        BufferedImage imagen = leer(contenido);
        return new Medidas(imagen.getWidth(), imagen.getHeight());
    }

    /**
     * Scales to an exact square.
     *
     * <p>US-03 asks for 1000x1000 and 400x400, both square, and the proposal
     * asks the business for square originals. A photo that is not square is
     * centre-cropped first rather than squashed: a stretched frame is worse than
     * a tighter one, and the operator recognises the product either way.
     */
    public byte[] redimensionar(byte[] contenido, int lado, String formato) {
        BufferedImage original = leer(contenido);
        BufferedImage cuadrada = recortarCuadrado(original);

        BufferedImage destino = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_RGB);
        Graphics2D lienzo = destino.createGraphics();
        lienzo.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        lienzo.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        lienzo.drawImage(cuadrada, 0, 0, lado, lado, null);
        lienzo.dispose();

        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            if (!ImageIO.write(destino, formato, salida)) {
                throw new ConflictoDeCatalogo("No se pudo generar la imagen en formato " + formato + ".");
            }
            return salida.toByteArray();
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo generar la imagen.");
        }
    }

    private BufferedImage recortarCuadrado(BufferedImage original) {
        int lado = Math.min(original.getWidth(), original.getHeight());
        int x = (original.getWidth() - lado) / 2;
        int y = (original.getHeight() - lado) / 2;
        return original.getSubimage(x, y, lado, lado);
    }

    private BufferedImage leer(byte[] contenido) {
        try {
            BufferedImage imagen = ImageIO.read(new ByteArrayInputStream(contenido));
            if (imagen == null) {
                throw new ConflictoDeCatalogo("El archivo no es una imagen que el sistema pueda leer.");
            }
            return imagen;
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("El archivo no es una imagen que el sistema pueda leer.");
        }
    }
}
