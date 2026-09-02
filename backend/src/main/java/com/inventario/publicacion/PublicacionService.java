package com.inventario.publicacion;

import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.publicacion.dto.CanalResponse;
import com.inventario.publicacion.dto.CambioDePublicacion;
import com.inventario.publicacion.dto.GuardarCanalRequest;
import com.inventario.publicacion.dto.GuardarCanalesRequest;
import com.inventario.publicacion.dto.GuardarPublicacionRequest;
import com.inventario.publicacion.dto.PublicacionResponse;
import com.inventario.publicacion.dto.ResultadoEdicionRapida;
import com.inventario.publicacion.dto.ResultadoImportacion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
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
    private final EvaluacionPublicacionService evaluacionPublicacion;

    public PublicacionService(PublicacionRepository publicacionRepository,
                              CanalRepository canalRepository,
                              SkuRepository skuRepository,
                              MovimientoRepository movimientoRepository,
                              LectorDeCodigos lectorDeCodigos,
                              EvaluacionPublicacionService evaluacionPublicacion) {
        this.publicacionRepository = publicacionRepository;
        this.canalRepository = canalRepository;
        this.skuRepository = skuRepository;
        this.movimientoRepository = movimientoRepository;
        this.lectorDeCodigos = lectorDeCodigos;
        this.evaluacionPublicacion = evaluacionPublicacion;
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

        BigDecimal costo = costosDe(List.of(skuId)).get(skuId);
        List<PublicacionResponse> respuestas = new ArrayList<>();
        for (Canal canal : canalRepository.findAllByOrderByNombreAsc()) {
            respuestas.add(componerUna(porCanal.get(canal.getId()), sku, canal, stock, costo));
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
        return componerUna(publicacion, sku, canal, stockDe(skuId), costosDe(List.of(skuId)).get(skuId));
    }

    // --- US-24: edición rápida de los tres canales ---------------------------

    /**
     * US-24: precio y cantidad de varios canales de un SKU, de una vez.
     *
     * <p>La cantidad que se escribe ES el tope de ese canal, tal como pide el
     * criterio. Y como el tope es un techo (regla 4), escribir más que el stock
     * no publica más: lo que se publique seguirá siendo el stock. Por eso se
     * exige confirmación explícita, para que quede claro que el número tecleado
     * no es el que va a ver la plataforma.
     */
    @Transactional
    public ResultadoEdicionRapida guardarCanales(UUID skuId, GuardarCanalesRequest peticion) {
        Sku sku = skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));
        long stock = stockDe(skuId);
        BigDecimal costo = costosDe(List.of(skuId)).get(skuId);

        if (!peticion.confirmaSobreStock()) {
            List<Integer> sobreStock = peticion.canales().stream()
                    .map(GuardarCanalesRequest.CanalEditado::cantidad)
                    .filter(cantidad -> cantidad != null && cantidad > stock)
                    .toList();
            if (!sobreStock.isEmpty()) {
                throw new ConflictoDeCatalogo("Estás publicando " + sobreStock.getFirst()
                        + " y solo hay " + stock + " en stock. La plataforma va a ver "
                        + stock + ", porque el tope es un techo y no un piso. Confirma si es lo que quieres.");
            }
        }

        List<PublicacionResponse> guardados = new java.util.ArrayList<>();
        for (GuardarCanalesRequest.CanalEditado editado : peticion.canales()) {
            Canal canal = canalRepository.findById(editado.canalId())
                    .orElseThrow(() -> new NoEncontrado("No existe uno de los canales."));

            Publicacion publicacion = publicacionRepository
                    .findBySkuIdAndCanalId(skuId, canal.getId())
                    .orElseGet(() -> {
                        Publicacion nueva = new Publicacion();
                        nueva.setSku(sku);
                        nueva.setCanal(canal);
                        return nueva;
                    });

            // "Editar la cantidad de un canal actualiza el tope de ese canal
            // para ese SKU": son el mismo número, no dos.
            publicacion.setTope(editado.cantidad());
            if (editado.precio() != null) {
                publicacion.setPrecio(editado.precio());
            }
            publicacionRepository.save(publicacion);
            guardados.add(componerUna(publicacion, sku, canal, stock, costo));
        }

        return new ResultadoEdicionRapida(guardados, evaluacionPublicacion.evaluar(List.of(skuId)));
    }

    // --- US-25: margen por canal ---------------------------------------------

    /**
     * US-25: "un reporte que ordena los productos por margen en cada canal".
     *
     * <p>Las publicaciones sin precio o sin costo promedio van al final: no
     * tienen margen todavía, que no es lo mismo que tenerlo en cero.
     */
    @Transactional(readOnly = true)
    public List<PublicacionResponse> margenes(UUID canalId) {
        List<Publicacion> publicaciones = canalId == null
                ? publicacionRepository.findAll()
                : publicacionRepository.deCanal(canalId);

        return componer(publicaciones).stream()
                .sorted((a, b) -> {
                    if (a.margen() == null && b.margen() == null) {
                        return a.sku().compareTo(b.sku());
                    }
                    if (a.margen() == null) {
                        return 1;
                    }
                    if (b.margen() == null) {
                        return -1;
                    }
                    return b.margen().compareTo(a.margen());
                })
                .toList();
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

        Map<UUID, BigDecimal> costos = costosDe(skuIds);

        return publicaciones.stream()
                .map(p -> componerUna(p, p.getSku(), p.getCanal(),
                        stock.getOrDefault(p.getSku().getId(), 0L),
                        costos.get(p.getSku().getId())))
                .toList();
    }

    /**
     * US-25: el costo promedio vigente de varios SKUs, que es el del último
     * movimiento de cada uno. En bloque: el reporte de márgenes recorre cientos
     * de publicaciones y pedirlo por fila era una consulta por cada una.
     */
    private Map<UUID, BigDecimal> costosDe(Collection<UUID> skuIds) {
        Map<UUID, BigDecimal> costos = new HashMap<>();
        if (skuIds.isEmpty()) {
            return costos;
        }
        for (Object[] fila : movimientoRepository.costoPromedioActualPorSku(skuIds)) {
            costos.put((UUID) fila[0], (BigDecimal) fila[1]);
        }
        return costos;
    }

    /** Una fila, exista o no todavía la publicación. */
    private PublicacionResponse componerUna(Publicacion publicacion, Sku sku, Canal canal,
                                            long stock, BigDecimal costo) {
        Integer tope = publicacion == null ? null : publicacion.getTope();
        int reserva = publicacion == null ? 0 : publicacion.getReserva();
        Integer topeEfectivo = CantidadPublicada.topeEfectivo(tope, canal.getTopePorDefecto());
        String skuExterno = publicacion == null ? null : publicacion.getSkuExterno();
        BigDecimal precio = publicacion == null ? null : publicacion.getPrecio();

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
                precio,
                skuExterno,
                stock,
                CantidadPublicada.calcular(topeEfectivo, stock, reserva),
                publicacion == null ? null : publicacion.getUltimaCantidadEnviada(),
                skuExterno != null,
                canal.getComisionPorcentaje(),
                Margen.comision(precio, canal.getComisionPorcentaje()),
                costo,
                Margen.calcular(precio, canal.getComisionPorcentaje(), costo));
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
