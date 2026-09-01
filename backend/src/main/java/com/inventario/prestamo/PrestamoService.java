package com.inventario.prestamo;

import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.movimiento.MovimientoService;
import com.inventario.movimiento.TipoMovimiento;
import com.inventario.prestamo.dto.CerrarPrestamoRequest;
import com.inventario.prestamo.dto.CierreResponse;
import com.inventario.prestamo.dto.EstadoDeCuentaResponse;
import com.inventario.prestamo.dto.GuardarTerceroRequest;
import com.inventario.prestamo.dto.PrestamoResponse;
import com.inventario.prestamo.dto.RegistrarPrestamoRequest;
import com.inventario.prestamo.dto.TerceroResponse;
import com.inventario.publicacion.EvaluacionPublicacionService;
import com.inventario.publicacion.dto.CambioDePublicacion;
import com.inventario.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * US-17, US-18 y US-19.
 *
 * <p>No hay columna de estado en {@code prestamo}: US-18 admite el cierre
 * parcial, así que un booleano mentiría. Lo pendiente es
 * {@code cantidad - SUM(cierres.cantidad)}, y de esa resta salen tanto el
 * listado de pendientes como el criterio "un préstamo cerrado deja de
 * aparecer".
 */
@Service
public class PrestamoService {

    private final PrestamoRepository prestamoRepository;
    private final PrestamoCierreRepository cierreRepository;
    private final TerceroRepository terceroRepository;
    private final SkuRepository skuRepository;
    private final MovimientoRepository movimientoRepository;
    private final MovimientoService movimientoService;
    private final EvaluacionPublicacionService evaluacionPublicacion;

    public PrestamoService(PrestamoRepository prestamoRepository,
                           PrestamoCierreRepository cierreRepository,
                           TerceroRepository terceroRepository,
                           SkuRepository skuRepository,
                           MovimientoRepository movimientoRepository,
                           MovimientoService movimientoService,
                           EvaluacionPublicacionService evaluacionPublicacion) {
        this.prestamoRepository = prestamoRepository;
        this.cierreRepository = cierreRepository;
        this.terceroRepository = terceroRepository;
        this.skuRepository = skuRepository;
        this.movimientoRepository = movimientoRepository;
        this.movimientoService = movimientoService;
        this.evaluacionPublicacion = evaluacionPublicacion;
    }

    // --- US-17: terceros ----------------------------------------------------

    @Transactional(readOnly = true)
    public List<TerceroResponse> listarTerceros(String texto) {
        List<Tercero> terceros = texto == null || texto.isBlank()
                ? terceroRepository.findAllByOrderByNombreAsc()
                : terceroRepository.buscar(texto.trim());
        return terceros.stream().map(TerceroResponse::de).toList();
    }

    @Transactional
    public TerceroResponse crearTercero(GuardarTerceroRequest peticion) {
        return TerceroResponse.de(guardarTercero(peticion));
    }

    private Tercero guardarTercero(GuardarTerceroRequest peticion) {
        String documento = limpiar(peticion.documentoIdentidad());
        if (documento != null) {
            terceroRepository.findByDocumentoIdentidad(documento).ifPresent(otro -> {
                throw new ConflictoDeCatalogo(
                        "El documento " + documento + " ya es de '" + otro.getNombre() + "'.");
            });
        }

        Tercero tercero = new Tercero();
        tercero.setNombre(peticion.nombre().trim());
        tercero.setDocumentoIdentidad(documento);
        tercero.setTelefono(limpiar(peticion.telefono()));
        return terceroRepository.save(tercero);
    }

    // --- US-17: registrar el préstamo ---------------------------------------

    @Transactional
    public ResultadoPrestamo registrar(RegistrarPrestamoRequest peticion, Usuario usuario) {
        if ((peticion.terceroId() == null) == (peticion.terceroNuevo() == null)) {
            // US-17 pide elegir uno registrado o crear uno nuevo. Mandar los dos
            // o ninguno no es ninguna de las dos cosas.
            throw new ConflictoDeCatalogo("Elige un tercero de la lista o crea uno nuevo.");
        }

        Tercero tercero = peticion.terceroId() != null
                ? terceroRepository.findById(peticion.terceroId())
                        .orElseThrow(() -> new NoEncontrado("No existe ese tercero."))
                : guardarTercero(peticion.terceroNuevo());

        Sku sku = skuRepository.findById(peticion.skuId())
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        Prestamo prestamo = new Prestamo();
        prestamo.setTercero(tercero);
        prestamo.setSku(sku);
        prestamo.setCantidad(peticion.cantidad());
        prestamo.setUsuario(usuario);
        prestamoRepository.saveAndFlush(prestamo);

        // El movimiento se escribe después de que el préstamo existe: lleva su
        // id, y es lo que permite cobrarlo y cerrarlo.
        movimientoService.registrarSalidaDePrestamo(prestamo, usuario);

        return new ResultadoPrestamo(
                verUno(prestamo),
                evaluacionPublicacion.evaluar(List.of(sku.getId())));
    }

    // --- US-18: cerrar el préstamo ------------------------------------------

    /**
     * US-18. El préstamo se bloquea antes de leer lo ya cerrado: el tope "los
     * cierres no pueden pasar de lo prestado" cruza filas y ninguna restricción
     * de la base lo puede sostener sola.
     */
    @Transactional
    public ResultadoPrestamo cerrar(UUID prestamoId, CerrarPrestamoRequest peticion, Usuario usuario) {
        Prestamo prestamo = prestamoRepository.bloquearParaCierre(prestamoId)
                .orElseThrow(() -> new NoEncontrado("No existe ese préstamo."));

        int cerrado = cerradoDe(List.of(prestamoId)).getOrDefault(prestamoId, 0);
        int pendiente = prestamo.getCantidad() - cerrado;
        if (pendiente <= 0) {
            throw new ConflictoDeCatalogo("Este préstamo ya está cerrado.");
        }
        if (peticion.cantidad() > pendiente) {
            throw new ConflictoDeCatalogo("Solo quedan " + pendiente
                    + " unidad(es) pendientes de este préstamo.");
        }

        PrestamoCierre cierre = new PrestamoCierre();
        cierre.setPrestamo(prestamo);
        cierre.setTipoCierre(peticion.tipoCierre());
        cierre.setCantidad(peticion.cantidad());
        cierre.setUsuario(usuario);

        Sku prestado = prestamo.getSku();
        List<UUID> afectados = new ArrayList<>();
        afectados.add(prestado.getId());

        switch (peticion.tipoCierre()) {
            case DEVOLUCION_MISMO -> {
                if (peticion.destino() == null) {
                    throw new ConflictoDeCatalogo("Elige si vuelve como vendible o como merma.");
                }
                cierre.setDestino(peticion.destino());
                cierreRepository.saveAndFlush(cierre);

                // Vuelve al costo con el que salió: es la misma mercadería.
                movimientoService.registrarEntradaDePrestamo(
                        cierre, prestado, peticion.cantidad(), costoDeSalida(prestamo), usuario);

                if (peticion.destino() == DestinoDevolucion.MERMA) {
                    // Entra y sale. El stock neto no cambia, y así la merma
                    // queda visible al filtrar los movimientos por motivo.
                    movimientoService.registrarSalidaDeCierre(
                            cierre, prestado, peticion.cantidad(), TipoMovimiento.SALIDA_MERMA, usuario);
                }
            }
            case ENTREGA_OTRO -> {
                if (peticion.skuRecibidoId() == null || peticion.costoRecibido() == null) {
                    throw new ConflictoDeCatalogo("Indica el SKU recibido y su costo.");
                }
                Sku recibido = skuRepository.findById(peticion.skuRecibidoId())
                        .orElseThrow(() -> new NoEncontrado("No existe el SKU recibido."));
                cierre.setSkuRecibido(recibido);
                cierre.setCostoRecibido(peticion.costoRecibido());
                cierreRepository.saveAndFlush(cierre);

                // Lo prestado no vuelve: su stock se queda abajo. Entra lo otro,
                // con su propio costo.
                movimientoService.registrarEntradaDePrestamo(
                        cierre, recibido, peticion.cantidad(), peticion.costoRecibido(), usuario);
                afectados.add(recibido.getId());
            }
            case PAGO_EFECTIVO -> {
                if (peticion.montoPagado() == null) {
                    throw new ConflictoDeCatalogo("Indica el monto cobrado.");
                }
                cierre.setMontoPagado(peticion.montoPagado());
                cierreRepository.saveAndFlush(cierre);

                // US-18 pide reclasificar el movimiento como venta, y la regla 2
                // no deja editarlo. Así que se escribe: la parte prestada vuelve
                // y sale vendida. El stock neto no se mueve -- la mercadería ya
                // no estaba -- y un reporte por motivo ve una venta de verdad
                // en lugar de un préstamo que nunca se cobró.
                movimientoService.registrarEntradaDePrestamo(
                        cierre, prestado, peticion.cantidad(), costoDeSalida(prestamo), usuario);
                movimientoService.registrarSalidaDeCierre(
                        cierre, prestado, peticion.cantidad(),
                        TipoMovimiento.SALIDA_VENTA_PRESENCIAL, usuario);
            }
        }

        return new ResultadoPrestamo(verUno(prestamo), evaluacionPublicacion.evaluar(afectados));
    }

    /** El costo con el que la mercadería salió prestada. */
    private BigDecimal costoDeSalida(Prestamo prestamo) {
        return movimientoRepository.salidaDePrestamo(prestamo.getId()).stream()
                .map(Movimiento::getCostoUnitario)
                .filter(costo -> costo != null)
                .findFirst()
                .orElse(null);
    }

    // --- US-17 y US-19: consultas -------------------------------------------

    @Transactional(readOnly = true)
    public List<PrestamoResponse> listar(boolean soloPendientes) {
        List<PrestamoResponse> todos = componer(prestamoRepository.todosConDetalle());
        return soloPendientes
                ? todos.stream().filter(p -> p.pendiente() > 0).toList()
                : todos;
    }

    @Transactional(readOnly = true)
    public PrestamoResponse ver(UUID id) {
        return verUno(prestamoRepository.findById(id)
                .orElseThrow(() -> new NoEncontrado("No existe ese préstamo.")));
    }

    private PrestamoResponse verUno(Prestamo prestamo) {
        return componer(List.of(prestamo)).getFirst();
    }

    /** US-19: todo lo que hay pendiente con un tercero, de una sola vez. */
    @Transactional(readOnly = true)
    public EstadoDeCuentaResponse estadoDeCuenta(UUID terceroId) {
        Tercero tercero = terceroRepository.findById(terceroId)
                .orElseThrow(() -> new NoEncontrado("No existe ese tercero."));

        List<PrestamoResponse> prestamos = componer(prestamoRepository.deTercero(terceroId));

        int pendientes = prestamos.stream().mapToInt(PrestamoResponse::pendiente).sum();
        BigDecimal valor = prestamos.stream()
                .map(PrestamoResponse::valorPendiente)
                .filter(v -> v != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<CierreResponse> cierres = prestamos.stream().flatMap(p -> p.cierres().stream()).toList();
        int enProducto = cierres.stream()
                .filter(c -> !c.tipoCierre().equals(TipoCierrePrestamo.PAGO_EFECTIVO.name()))
                .mapToInt(CierreResponse::cantidad).sum();
        int enEfectivo = cierres.stream()
                .filter(c -> c.tipoCierre().equals(TipoCierrePrestamo.PAGO_EFECTIVO.name()))
                .mapToInt(CierreResponse::cantidad).sum();
        BigDecimal pagado = cierres.stream()
                .map(CierreResponse::montoPagado)
                .filter(m -> m != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new EstadoDeCuentaResponse(
                TerceroResponse.de(tercero), prestamos, pendientes, valor,
                enProducto, enEfectivo, pagado);
    }

    /** Arma las respuestas resolviendo lo cerrado y el costo en dos consultas. */
    private List<PrestamoResponse> componer(List<Prestamo> prestamos) {
        if (prestamos.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = prestamos.stream().map(Prestamo::getId).toList();
        Map<UUID, Integer> cerrado = cerradoDe(ids);

        Map<UUID, List<CierreResponse>> cierres = new HashMap<>();
        for (PrestamoCierre cierre : cierreRepository.deLosPrestamos(ids)) {
            cierres.computeIfAbsent(cierre.getPrestamo().getId(), k -> new ArrayList<>())
                    .add(CierreResponse.de(cierre));
        }

        List<UUID> skuIds = prestamos.stream().map(p -> p.getSku().getId()).distinct().toList();
        Map<UUID, BigDecimal> costos = new HashMap<>();
        for (Object[] fila : movimientoRepository.costoPromedioActualPorSku(skuIds)) {
            costos.put((UUID) fila[0], (BigDecimal) fila[1]);
        }

        return prestamos.stream()
                .map(prestamo -> PrestamoResponse.de(
                        prestamo,
                        cerrado.getOrDefault(prestamo.getId(), 0),
                        costos.get(prestamo.getSku().getId()),
                        cierres.getOrDefault(prestamo.getId(), List.of())))
                .toList();
    }

    private Map<UUID, Integer> cerradoDe(Collection<UUID> prestamoIds) {
        Map<UUID, Integer> porPrestamo = new HashMap<>();
        for (Object[] fila : cierreRepository.cerradoPorPrestamo(prestamoIds)) {
            porPrestamo.put((UUID) fila[0], ((Number) fila[1]).intValue());
        }
        return porPrestamo;
    }

    /** El préstamo como quedó, más lo que habría que enviarle a los canales. */
    public record ResultadoPrestamo(PrestamoResponse prestamo, List<CambioDePublicacion> publicacion) {
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }
}
