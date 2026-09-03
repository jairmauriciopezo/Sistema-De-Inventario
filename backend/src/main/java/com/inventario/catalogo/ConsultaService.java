package com.inventario.catalogo;

import com.inventario.catalogo.dto.CanalPrecioResponse;
import com.inventario.catalogo.dto.FiltroHistorial;
import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.catalogo.dto.ProductoDetalleResponse;
import com.inventario.catalogo.dto.SkuDetalleResponse;
import com.inventario.catalogo.dto.SkuVentaResponse;
import com.inventario.common.NoEncontrado;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.publicacion.Canal;
import com.inventario.publicacion.CanalRepository;
import com.inventario.publicacion.Publicacion;
import com.inventario.publicacion.PublicacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** US-04: reading the catalogue. Nothing here writes. */
@Service
public class ConsultaService {

    private final ProductoRepository productoRepository;
    private final SkuRepository skuRepository;
    private final MovimientoRepository movimientoRepository;
    private final PublicacionRepository publicacionRepository;
    private final CanalRepository canalRepository;

    public ConsultaService(ProductoRepository productoRepository,
                           SkuRepository skuRepository,
                           MovimientoRepository movimientoRepository,
                           PublicacionRepository publicacionRepository,
                           CanalRepository canalRepository) {
        this.productoRepository = productoRepository;
        this.skuRepository = skuRepository;
        this.movimientoRepository = movimientoRepository;
        this.publicacionRepository = publicacionRepository;
        this.canalRepository = canalRepository;
    }

    /** US-04: search by nombre, SKU and UPC, filtering as the user types. */
    @Transactional(readOnly = true)
    public List<Producto> buscar(String texto) {
        if (texto == null || texto.isBlank()) {
            return productoRepository.findAllByOrderByNombreAsc();
        }

        List<UUID> ids = productoRepository.buscarIds(texto.trim());
        return ids.isEmpty() ? List.of() : productoRepository.findByIdInOrderByNombreAsc(ids);
    }

    /** US-11: SKUs by text, for the line picker. Only active ones can be received. */
    @Transactional(readOnly = true)
    public List<Sku> buscarSkus(String texto) {
        List<Producto> productos = buscar(texto);
        return productos.stream()
                .flatMap(producto -> producto.getSkus().stream())
                .filter(Sku::isActivo)
                .sorted(Comparator.comparing(Sku::getSku))
                .limit(50)
                .toList();
    }

    /**
     * US-16: resolver un código de barras escaneado.
     *
     * <p>Endpoint aparte de la búsqueda por texto porque escanear es otra
     * intención: un texto que contenga esos dígitos no es un escaneo, y el
     * operador que apunta la pistola espera el producto, no una lista de
     * coincidencias parciales.
     */
    @Transactional(readOnly = true)
    public List<SkuVentaResponse> porUpc(String upc) {
        if (upc == null || upc.isBlank()) {
            return List.of();
        }
        List<Sku> skus = skuRepository.porUpc(upc.trim());
        Map<UUID, Long> stock = stockPorSku(skus.stream().map(Sku::getId).toList());
        return skus.stream()
                .map(sku -> SkuVentaResponse.de(sku, stock.getOrDefault(sku.getId(), 0L)))
                .toList();
    }

    /** US-16: el SKU elegido, con lo que la pantalla necesita mostrar. */
    @Transactional(readOnly = true)
    public SkuVentaResponse paraVenta(UUID skuId) {
        Sku sku = skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));
        return SkuVentaResponse.de(sku, stockPorSku(List.of(skuId)).getOrDefault(skuId, 0L));
    }

    @Transactional(readOnly = true)
    public ProductoDetalleResponse detalle(UUID productoId) {
        Producto producto = productoRepository.findWithSkusById(productoId)
                .orElseThrow(() -> new NoEncontrado("No existe ese producto."));

        List<Sku> skus = producto.getSkus().stream()
                .sorted(Comparator.comparing(s -> s.getVarianteValor() == null ? "" : s.getVarianteValor()))
                .toList();
        List<UUID> skuIds = skus.stream().map(Sku::getId).toList();

        Map<UUID, Long> stock = stockPorSku(skuIds);
        Set<UUID> contados = new HashSet<>(movimientoRepository.skusConInventarioInicialVivo(skuIds));
        Map<UUID, BigDecimal> costos = costoPromedioPorSku(skuIds);
        Map<UUID, List<Publicacion>> publicaciones = publicacionesPorSku(skuIds);
        List<Canal> canales = canalRepository.findAllByOrderByNombreAsc();

        List<SkuDetalleResponse> detalle = skus.stream()
                .map(sku -> new SkuDetalleResponse(
                        sku.getId(), sku.getSku(), sku.getUpc(),
                        sku.getVarianteNombre(), sku.getVarianteValor(), sku.isActivo(),
                        stock.getOrDefault(sku.getId(), 0L),
                        costos.get(sku.getId()),
                        contados.contains(sku.getId()),
                        canalesDe(canales, publicaciones.getOrDefault(sku.getId(), List.of()),
                                costos.get(sku.getId()))))
                .toList();

        long total = detalle.stream().mapToLong(SkuDetalleResponse::stock).sum();

        return new ProductoDetalleResponse(
                producto.getId(), producto.getCodigo(), producto.getNombre(), producto.getMarca(),
                producto.isActivo(), producto.getFoto400Url(), total, detalle);
    }

    /** US-04: the complete movement history of one SKU. */
    @Transactional(readOnly = true)
    public List<MovimientoResponse> historial(UUID skuId) {
        return historial(skuId, FiltroHistorial.vacio());
    }

    /**
     * US-36: the history of one SKU, with the running balance and the filters.
     *
     * <p>The balance is computed over the WHOLE history and the filter is
     * applied afterwards, on purpose. Summing only the rows that survive the
     * filter would print a number that never existed: asking for "just the
     * mermas of March" would show the shelf going 3, 2, 1 as if nothing else
     * had ever moved. What a person needs from a filtered ledger is where the
     * stock really stood at each of those moments.
     */
    @Transactional(readOnly = true)
    public List<MovimientoResponse> historial(UUID skuId, FiltroHistorial filtro) {
        Sku sku = skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        Set<UUID> anulados = new HashSet<>(movimientoRepository.idsAnuladosDe(sku.getId()));

        List<MovimientoResponse> historia = new java.util.ArrayList<>();
        int saldo = 0;
        for (Movimiento m : movimientoRepository.historialDe(sku.getId())) {
            saldo += m.getCantidad();
            if (!alcanzado(m, filtro)) {
                continue;
            }
            historia.add(new MovimientoResponse(
                    m.getId(),
                    m.getTipo().name(),
                    m.getCantidad(),
                    m.getOcurridoEn(),
                    m.getCanalOrigen().name(),
                    m.getMotivo(),
                    m.getReferencia(),
                    m.getCostoUnitario(),
                    m.getCostoPromedioResultante(),
                    m.getUsuario().getNombre(),
                    saldo,
                    anulados.contains(m.getId()),
                    m.getMovimientoAnulado() == null ? null : m.getMovimientoAnulado().getId()));
        }
        return historia;
    }

    /** El código del SKU, para nombrar el archivo con algo que se reconozca. */
    @Transactional(readOnly = true)
    public String codigoDeSku(UUID skuId) {
        return skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."))
                .getSku();
    }

    /** US-36: el mismo historial que se está viendo, como archivo. */
    @Transactional(readOnly = true)
    public byte[] historialEnExcel(UUID skuId, FiltroHistorial filtro) {
        Sku sku = skuRepository.findById(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));
        return GeneradorDeHistorial.generar(sku.getSku(), historial(skuId, filtro));
    }

    private boolean alcanzado(Movimiento movimiento, FiltroHistorial filtro) {
        OffsetDateTime desde = filtro.desdeInstante();
        OffsetDateTime hasta = filtro.hastaInstante();
        return (desde == null || !movimiento.getOcurridoEn().isBefore(desde))
                && (hasta == null || movimiento.getOcurridoEn().isBefore(hasta))
                && (filtro.tipo() == null || movimiento.getTipo() == filtro.tipo())
                && (filtro.canal() == null || movimiento.getCanalOrigen() == filtro.canal());
    }

    /** Rule 1: stock is the sum of the movements, computed here and stored nowhere. */
    @Transactional(readOnly = true)
    public Map<UUID, Long> stockPorSku(List<UUID> skuIds) {
        if (skuIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> porSku = new HashMap<>();
        for (Object[] fila : movimientoRepository.sumarCantidadPorSku(skuIds)) {
            porSku.put((UUID) fila[0], ((Number) fila[1]).longValue());
        }
        return porSku;
    }

    private Map<UUID, BigDecimal> costoPromedioPorSku(List<UUID> skuIds) {
        if (skuIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, BigDecimal> porSku = new HashMap<>();
        for (Object[] fila : movimientoRepository.costoPromedioActualPorSku(skuIds)) {
            porSku.put((UUID) fila[0], (BigDecimal) fila[1]);
        }
        return porSku;
    }

    private Map<UUID, List<Publicacion>> publicacionesPorSku(List<UUID> skuIds) {
        if (skuIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<Publicacion>> porSku = new HashMap<>();
        for (Publicacion publicacion : publicacionRepository.deLosSkus(skuIds)) {
            porSku.computeIfAbsent(publicacion.getSku().getId(), k -> new java.util.ArrayList<>())
                    .add(publicacion);
        }
        return porSku;
    }

    /**
     * Every configured channel appears, with a null price when this SKU has no
     * publicacion there yet. Dropping the channel would hide exactly the gap
     * US-23 wants reported.
     */
    private List<CanalPrecioResponse> canalesDe(List<Canal> canales, List<Publicacion> publicaciones,
                                                BigDecimal costoPromedio) {
        return canales.stream()
                .map(canal -> {
                    BigDecimal precio = publicaciones.stream()
                            .filter(p -> p.getCanal().getId().equals(canal.getId()))
                            .findFirst()
                            .map(Publicacion::getPrecio)
                            .orElse(null);
                    String skuExterno = publicaciones.stream()
                            .filter(p -> p.getCanal().getId().equals(canal.getId()))
                            .findFirst()
                            .map(Publicacion::getSkuExterno)
                            .orElse(null);

                    return new CanalPrecioResponse(
                            canal.getCodigo(), canal.getNombre(), precio, skuExterno,
                            canal.isActivo(),
                            canal.getComisionPorcentaje(),
                            com.inventario.publicacion.Margen.comision(precio, canal.getComisionPorcentaje()),
                            costoPromedio,
                            com.inventario.publicacion.Margen.calcular(
                                    precio, canal.getComisionPorcentaje(), costoPromedio));
                })
                .toList();
    }
}
