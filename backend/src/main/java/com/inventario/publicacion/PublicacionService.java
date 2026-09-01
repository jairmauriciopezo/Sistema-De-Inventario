package com.inventario.publicacion;

import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.publicacion.dto.CanalResponse;
import com.inventario.publicacion.dto.GuardarCanalRequest;
import com.inventario.publicacion.dto.GuardarPublicacionRequest;
import com.inventario.publicacion.dto.PublicacionResponse;
import com.inventario.publicacion.dto.ResultadoImportacion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * US-20 (topes y reserva) y US-23 (códigos externos).
 *
 * <p>Nada de acá envía nada a ninguna plataforma: eso es US-21. Lo que se
 * configura acá es con qué números se va a calcular cuando ese envío exista.
 */
@Service
public class PublicacionService {

    private final PublicacionRepository publicacionRepository;
    private final CanalRepository canalRepository;
    private final SkuRepository skuRepository;
    private final MovimientoRepository movimientoRepository;
    private final LectorDeCodigos lectorDeCodigos;

    public PublicacionService(PublicacionRepository publicacionRepository,
                              CanalRepository canalRepository,
                              SkuRepository skuRepository,
                              MovimientoRepository movimientoRepository,
                              LectorDeCodigos lectorDeCodigos) {
        this.publicacionRepository = publicacionRepository;
        this.canalRepository = canalRepository;
        this.skuRepository = skuRepository;
        this.movimientoRepository = movimientoRepository;
        this.lectorDeCodigos = lectorDeCodigos;
    }

    // --- US-20: canales ------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CanalResponse> listarCanales() {
        return canalRepository.findAllByOrderByNombreAsc().stream()
                .map(canal -> CanalResponse.de(
                        canal,
                        publicacionRepository.countByCanalId(canal.getId()),
                        publicacionRepository.countByCanalIdAndSkuExternoIsNull(canal.getId())))
                .toList();
    }

    /** US-20: "existe un valor por defecto aplicable a los SKUs sin tope propio". */
    @Transactional
    public CanalResponse guardarCanal(UUID canalId, GuardarCanalRequest peticion) {
        Canal canal = canalRepository.findById(canalId)
                .orElseThrow(() -> new NoEncontrado("No existe ese canal."));

        canal.setTopePorDefecto(peticion.topePorDefecto());
        canal.setComisionPorcentaje(peticion.comisionPorcentaje());
        canal.setActivo(peticion.activo());
        canalRepository.save(canal);

        return CanalResponse.de(canal,
                publicacionRepository.countByCanalId(canalId),
                publicacionRepository.countByCanalIdAndSkuExternoIsNull(canalId));
    }

    // --- US-20 y US-23: publicaciones ---------------------------------------

    /** Las publicaciones de un canal, con su cantidad publicada ya calculada. */
    @Transactional(readOnly = true)
    public List<PublicacionResponse> deCanal(UUID canalId, boolean soloSinCodigo) {
        canalRepository.findById(canalId)
                .orElseThrow(() -> new NoEncontrado("No existe ese canal."));

        List<Publicacion> publicaciones = publicacionRepository.deCanal(canalId);
        return componer(publicaciones).stream()
                .filter(p -> !soloSinCodigo || !p.sincronizable())
                .toList();
    }

    /**
     * Las publicaciones de un SKU, una por canal configurado.
     *
     * <p>Devuelve todos los canales, tengan fila o no: US-23 trata "todavía sin
     * código externo" como un estado real y reportable, y esconder el canal lo
     * escondería.
     */
    @Transactional(readOnly = true)
    public List<PublicacionResponse> deSku(UUID skuId) {
        Sku sku = skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        long stock = stockDe(skuId);
        Map<UUID, Publicacion> porCanal = new HashMap<>();
        for (Publicacion publicacion : publicacionRepository.deLosSkus(List.of(skuId))) {
            porCanal.put(publicacion.getCanal().getId(), publicacion);
        }

        List<PublicacionResponse> respuestas = new ArrayList<>();
        for (Canal canal : canalRepository.findAllByOrderByNombreAsc()) {
            respuestas.add(componerUna(porCanal.get(canal.getId()), sku, canal, stock));
        }
        return respuestas;
    }

    /**
     * US-20 y US-23: el tope, la reserva y el código externo de un SKU en un
     * canal. Crea la fila si todavía no existía.
     */
    @Transactional
    public PublicacionResponse guardar(UUID skuId, UUID canalId, GuardarPublicacionRequest peticion) {
        Sku sku = skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));
        Canal canal = canalRepository.findById(canalId)
                .orElseThrow(() -> new NoEncontrado("No existe ese canal."));

        Publicacion publicacion = publicacionRepository
                .findBySkuIdAndCanalId(skuId, canalId)
                .orElseGet(() -> {
                    Publicacion nueva = new Publicacion();
                    nueva.setSku(sku);
                    nueva.setCanal(canal);
                    return nueva;
                });

        publicacion.setTope(peticion.tope());
        if (peticion.reserva() != null) {
            publicacion.setReserva(peticion.reserva());
        }
        if (peticion.precio() != null) {
            publicacion.setPrecio(peticion.precio());
        }
        publicacion.setSkuExterno(limpiar(peticion.skuExterno()));
        if (peticion.activo() != null) {
            publicacion.setActivo(peticion.activo());
        }

        guardarCuidandoElCodigo(publicacion, canal);
        return componerUna(publicacion, sku, canal, stockDe(skuId));
    }

    // --- US-23: importar el cruce por UPC ------------------------------------

    /**
     * US-23: "se puede importar la equivalencia cruzando los catálogos
     * exportados por UPC".
     *
     * <p>Un código de la plataforma que cae sobre varias variantes nuestras NO
     * se asigna: la regla 10 permite que el UPC se repita, y elegir una al azar
     * dejaría el código apuntando al armazón equivocado sin que nadie se entere.
     */
    @Transactional
    public ResultadoImportacion importarCodigos(UUID canalId, MultipartFile archivo) {
        Canal canal = canalRepository.findById(canalId)
                .orElseThrow(() -> new NoEncontrado("No existe ese canal."));
        if (archivo == null || archivo.isEmpty()) {
            throw new ConflictoDeCatalogo("Adjunta el archivo exportado de la plataforma.");
        }

        List<LectorDeCodigos.FilaDeCodigo> filas;
        try {
            filas = lectorDeCodigos.leer(archivo.getInputStream());
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo leer el archivo.");
        }

        int asignados = 0;
        List<ResultadoImportacion.FilaImportada> ambiguos = new ArrayList<>();
        List<ResultadoImportacion.FilaImportada> sinPareja = new ArrayList<>();

        for (LectorDeCodigos.FilaDeCodigo fila : filas) {
            if (fila.codigoExterno() == null || fila.upc() == null) {
                sinPareja.add(new ResultadoImportacion.FilaImportada(
                        fila.fila(), fila.codigoExterno(), fila.upc(), List.of()));
                continue;
            }

            List<Sku> candidatos = skuRepository.porUpc(fila.upc());
            if (candidatos.isEmpty()) {
                sinPareja.add(new ResultadoImportacion.FilaImportada(
                        fila.fila(), fila.codigoExterno(), fila.upc(), List.of()));
            } else if (candidatos.size() > 1) {
                ambiguos.add(new ResultadoImportacion.FilaImportada(
                        fila.fila(), fila.codigoExterno(), fila.upc(),
                        candidatos.stream().map(Sku::getSku).toList()));
            } else {
                asignar(canal, candidatos.getFirst(), fila.codigoExterno());
                asignados++;
            }
        }

        return new ResultadoImportacion(asignados, ambiguos, sinPareja);
    }

    private void asignar(Canal canal, Sku sku, String codigoExterno) {
        Publicacion publicacion = publicacionRepository
                .findBySkuIdAndCanalId(sku.getId(), canal.getId())
                .orElseGet(() -> {
                    Publicacion nueva = new Publicacion();
                    nueva.setSku(sku);
                    nueva.setCanal(canal);
                    return nueva;
                });
        publicacion.setSkuExterno(codigoExterno.trim());
        guardarCuidandoElCodigo(publicacion, canal);
    }

    /**
     * Dentro de un canal un código externo apunta a exactamente un SKU: sin eso
     * US-26 no podría resolver a qué SKU descuenta una línea de orden. La base
     * lo garantiza con un índice único; acá se traduce a un mensaje que dice
     * cuál es el SKU que ya lo tiene.
     */
    private void guardarCuidandoElCodigo(Publicacion publicacion, Canal canal) {
        String codigo = publicacion.getSkuExterno();
        if (codigo != null) {
            publicacionRepository.porCodigoExterno(canal.getId(), codigo)
                    .filter(otra -> !otra.getSku().getId().equals(publicacion.getSku().getId()))
                    .ifPresent(otra -> {
                        throw new ConflictoDeCatalogo("En " + canal.getNombre() + " el código '"
                                + codigo + "' ya es de " + otra.getSku().getSku() + ".");
                    });
        }
        publicacionRepository.save(publicacion);
    }

    // --- armado --------------------------------------------------------------

    private List<PublicacionResponse> componer(List<Publicacion> publicaciones) {
        if (publicaciones.isEmpty()) {
            return List.of();
        }
        List<UUID> skuIds = publicaciones.stream().map(p -> p.getSku().getId()).distinct().toList();
        Map<UUID, Long> stock = new LinkedHashMap<>();
        for (Object[] fila : movimientoRepository.sumarCantidadPorSku(skuIds)) {
            stock.put((UUID) fila[0], ((Number) fila[1]).longValue());
        }

        return publicaciones.stream()
                .map(p -> componerUna(p, p.getSku(), p.getCanal(),
                        stock.getOrDefault(p.getSku().getId(), 0L)))
                .toList();
    }

    /** Una fila, exista o no todavía la publicación. */
    private PublicacionResponse componerUna(Publicacion publicacion, Sku sku, Canal canal, long stock) {
        Integer tope = publicacion == null ? null : publicacion.getTope();
        int reserva = publicacion == null ? 0 : publicacion.getReserva();
        Integer topeEfectivo = CantidadPublicada.topeEfectivo(tope, canal.getTopePorDefecto());
        String skuExterno = publicacion == null ? null : publicacion.getSkuExterno();

        return new PublicacionResponse(
                publicacion == null ? null : publicacion.getId(),
                sku.getId(),
                sku.getSku(),
                sku.getProducto().getNombre(),
                sku.getVarianteValor(),
                canal.getId(),
                canal.getNombre(),
                canal.getCodigo(),
                canal.isActivo(),
                tope,
                topeEfectivo,
                reserva,
                publicacion == null ? null : publicacion.getPrecio(),
                skuExterno,
                stock,
                CantidadPublicada.calcular(topeEfectivo, stock, reserva),
                publicacion == null ? null : publicacion.getUltimaCantidadEnviada(),
                skuExterno != null);
    }

    private long stockDe(UUID skuId) {
        return movimientoRepository.sumarCantidadPorSku(List.of(skuId)).stream()
                .map(fila -> ((Number) fila[1]).longValue())
                .findFirst()
                .orElse(0L);
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }
}
