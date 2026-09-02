package com.inventario.movimiento;

import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.compras.LineaDoc;
import com.inventario.prestamo.Prestamo;
import com.inventario.prestamo.PrestamoCierre;
import com.inventario.catalogo.dto.MovimientoDeReporteResponse;
import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.movimiento.dto.AjustarPorConteoRequest;
import com.inventario.movimiento.dto.ProgresoConteo;
import com.inventario.movimiento.dto.ResultadoAjuste;
import com.inventario.movimiento.dto.RegistrarInventarioInicialRequest;
import com.inventario.movimiento.dto.RegistrarSalidaRequest;
import com.inventario.movimiento.dto.ResultadoSalida;
import com.inventario.publicacion.EvaluacionPublicacionService;
import com.inventario.publicacion.dto.CambioDePublicacion;
import com.inventario.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The only way a movement is written.
 *
 * <p>US-06: there is no operation here that overwrites a stock, because there is
 * no stock to overwrite -- it is the sum of these rows. Nothing here updates or
 * deletes a movement either; correcting one means inserting its inverse.
 */
@Service
public class MovimientoService {

    /** US-15. El préstamo no está: lo abre US-17, con su tercero. */
    private static final java.util.Set<TipoMovimiento> MOTIVOS_DE_SALIDA = java.util.EnumSet.of(
            TipoMovimiento.SALIDA_VENTA_PRESENCIAL,
            TipoMovimiento.SALIDA_MERMA,
            TipoMovimiento.SALIDA_USO_INTERNO);

    private final MovimientoRepository movimientoRepository;
    private final SkuRepository skuRepository;
    private final EvaluacionPublicacionService evaluacionPublicacion;

    public MovimientoService(MovimientoRepository movimientoRepository,
                             SkuRepository skuRepository,
                             EvaluacionPublicacionService evaluacionPublicacion) {
        this.movimientoRepository = movimientoRepository;
        this.skuRepository = skuRepository;
        this.evaluacionPublicacion = evaluacionPublicacion;
    }

    /** US-09: the initial inventory of one SKU, with its own date. */
    @Transactional
    public Movimiento registrarInventarioInicial(UUID skuId,
                                                 RegistrarInventarioInicialRequest peticion,
                                                 Usuario usuario) {
        // Locks the sku row first: two operators counting the same shelf at once
        // would both pass the check below, and only this serialises them.
        Sku sku = skuRepository.bloquearParaConteo(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        if (!movimientoRepository.inventarioInicialVivoDe(skuId).isEmpty()) {
            throw new ConflictoDeCatalogo(
                    "Este SKU ya tiene su inventario inicial. Si estaba equivocado, anúlalo y regístralo de nuevo.");
        }

        OffsetDateTime cuando = peticion.ocurridoEn() == null ? OffsetDateTime.now() : peticion.ocurridoEn();
        if (cuando.isAfter(OffsetDateTime.now().plusMinutes(5))) {
            throw new ConflictoDeCatalogo("La fecha del conteo no puede estar en el futuro.");
        }

        // US-10: what came in has to say what it cost, or the average of every
        // later sale is a number nobody can defend. A counted empty shelf is
        // the one case with nothing to value.
        if (peticion.cantidad() > 0 && peticion.costoUnitario() == null) {
            throw new ConflictoDeCatalogo(
                    "Indica el costo unitario de lo que contaste, para poder valorizar el inventario.");
        }

        Valorizacion valor = valorizar(skuId, peticion.cantidad(), peticion.costoUnitario(),
                peticion.cantidad() > 0);

        return registrar(Movimiento.builder()
                .sku(sku)
                .tipo(TipoMovimiento.INVENTARIO_INICIAL)
                .cantidad(peticion.cantidad())
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .canalOrigen(CanalOrigen.INTERNO)
                .referencia(limpiar(peticion.referencia()))
                .usuario(usuario)
                .ocurridoEn(cuando)
                .build()).movimiento();
    }

    /**
     * US-07: annulling inserts the inverse row pointing at the original. The
     * original is never touched -- rule 1 forbids it and the trigger of V6
     * rejects it -- so "annulled" is the existence of this row.
     */
    @Transactional
    public Movimiento anular(UUID movimientoId, String motivo, Usuario usuario) {
        Movimiento original = movimientoRepository.findById(movimientoId)
                .orElseThrow(() -> new NoEncontrado("No existe ese movimiento."));

        if (original.getMovimientoAnulado() != null) {
            // Not spelled out in US-07, and refused on purpose: a chain of
            // annulments is unreadable in a ledger, and re-registering the
            // movement says the same thing plainly.
            throw new ConflictoDeCatalogo(
                    "Una anulación no se anula. Si hace falta, registra el movimiento de nuevo.");
        }
        if (movimientoRepository.existsByMovimientoAnuladoId(movimientoId)) {
            throw new ConflictoDeCatalogo("Este movimiento ya fue anulado.");
        }

        // US-10: the reversal carries the original's own cost. When the
        // original was an entry, feeding that cost back with a negative
        // quantity backs out exactly what it put into the average; when it was
        // an exit, the units return at the value they left at and the average
        // does not move.
        Valorizacion valor = valorizar(original.getSku().getId(), -original.getCantidad(),
                original.getCostoUnitario(), original.getCantidad() > 0);

        return registrar(Movimiento.builder()
                .sku(original.getSku())
                .tipo(original.getTipo())
                // Inverted, so the pair nets to zero in the stock and in any
                // report grouped by tipo.
                .cantidad(-original.getCantidad())
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                // The origin of the original, for the same reason.
                .canalOrigen(original.getCanalOrigen())
                .motivo(motivo.trim())
                .movimientoAnulado(original)
                .referencia(original.getReferencia())
                .usuario(usuario)
                // Today, not the original's date: the correction happened now,
                // and the ledger reads in the order things were decided.
                .ocurridoEn(OffsetDateTime.now())
                .build()).movimiento();
    }

    /**
     * US-15 y US-16: mercadería que sale, con el motivo que la explica.
     *
     * <p>El motivo es el tipo del movimiento. El préstamo se queda afuera a
     * propósito: US-17 exige elegir un tercero y abrir un préstamo pendiente, y
     * una SALIDA_PRESTAMO suelta sin tercero sería un préstamo que nadie puede
     * cobrar ni cerrar.
     *
     * <p>La fila del SKU se bloquea antes de mirar el stock. Sin eso dos
     * operadores vendiendo la última unidad pasan los dos la validación.
     */
    @Transactional
    public ResultadoSalida registrarSalida(UUID skuId, RegistrarSalidaRequest peticion, Usuario usuario) {
        if (!MOTIVOS_DE_SALIDA.contains(peticion.tipo())) {
            throw new ConflictoDeCatalogo(peticion.tipo() == TipoMovimiento.SALIDA_PRESTAMO
                    ? "Un préstamo se registra desde su propia pantalla, eligiendo a quién se le presta."
                    : "Ese motivo no corresponde a una salida.");
        }

        Sku sku = skuRepository.bloquearParaConteo(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        long stockAnterior = stockDe(skuId);
        if (peticion.cantidad() > stockAnterior) {
            // US-15: no se permite una salida mayor al stock disponible. El
            // mensaje dice el número porque el operador tiene el producto en la
            // mano y necesita saber contra qué está.
            throw new ConflictoDeCatalogo("No hay stock suficiente: quedan " + stockAnterior
                    + " y estás sacando " + peticion.cantidad() + ".");
        }

        // US-10: la salida se valoriza al promedio vigente y no lo mueve.
        Valorizacion valor = valorizar(skuId, -peticion.cantidad(), null, false);

        Registro registro = registrar(Movimiento.builder()
                .sku(sku)
                .tipo(peticion.tipo())
                .cantidad(-peticion.cantidad())
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .motivo(limpiar(peticion.nota()))
                // Derivado del tipo y nunca enviado por el cliente: el origen de
                // un asiento es un hecho, y así la venta de US-16 y la de la
                // pantalla de US-15 no pueden discrepar.
                .canalOrigen(peticion.tipo() == TipoMovimiento.SALIDA_VENTA_PRESENCIAL
                        ? CanalOrigen.PRESENCIAL
                        : CanalOrigen.INTERNO)
                .referencia(limpiar(peticion.referencia()))
                .usuario(usuario)
                .ocurridoEn(OffsetDateTime.now())
                .build());

        return new ResultadoSalida(
                MovimientoResponse.recienCreado(registro.movimiento()),
                stockAnterior - peticion.cantidad(),
                registro.cambios());
    }

    /**
     * US-17: la mercadería que sale prestada.
     *
     * <p>Pasa por acá y no por {@link #registrarSalida} porque un préstamo
     * exige su tercero: el movimiento queda enlazado al préstamo, que es lo que
     * permite cobrarlo y cerrarlo después.
     */
    @Transactional
    public Movimiento registrarSalidaDePrestamo(Prestamo prestamo, Usuario usuario) {
        Sku sku = skuRepository.bloquearParaConteo(prestamo.getSku().getId())
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        long stockAnterior = stockDe(sku.getId());
        if (prestamo.getCantidad() > stockAnterior) {
            throw new ConflictoDeCatalogo("No hay stock suficiente: quedan " + stockAnterior
                    + " y estás prestando " + prestamo.getCantidad() + ".");
        }

        Valorizacion valor = valorizar(sku.getId(), -prestamo.getCantidad(), null, false);

        return registrar(Movimiento.builder()
                .sku(sku)
                .tipo(TipoMovimiento.SALIDA_PRESTAMO)
                .cantidad(-prestamo.getCantidad())
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .canalOrigen(CanalOrigen.INTERNO)
                .prestamo(prestamo)
                .usuario(usuario)
                .ocurridoEn(OffsetDateTime.now())
                .build()).movimiento();
    }

    /**
     * US-18: mercadería que vuelve al inventario por un cierre de préstamo.
     *
     * <p>El costo viene dado por quien llama: lo devuelto vuelve al costo con
     * el que salió, y lo entregado a cambio entra con el suyo.
     */
    @Transactional
    public Movimiento registrarEntradaDePrestamo(PrestamoCierre cierre, Sku sku, int cantidad,
                                                 BigDecimal costo, Usuario usuario) {
        Sku bloqueado = skuRepository.bloquearParaConteo(sku.getId())
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        Valorizacion valor = valorizar(bloqueado.getId(), cantidad, costo, true);

        return registrar(Movimiento.builder()
                .sku(bloqueado)
                .tipo(TipoMovimiento.ENTRADA_DEVOLUCION_PRESTAMO)
                .cantidad(cantidad)
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .canalOrigen(CanalOrigen.INTERNO)
                .prestamoCierre(cierre)
                .usuario(usuario)
                .ocurridoEn(OffsetDateTime.now())
                .build()).movimiento();
    }

    /**
     * US-18: una salida enlazada a un cierre de préstamo.
     *
     * <p>La usan dos ramas. La devolución que vuelve como merma entra y sale,
     * para que la merma quede visible al filtrar por motivo. El pago en
     * efectivo entra y se vende: la regla 2 no deja reclasificar el movimiento
     * original, así que la reclasificación se escribe, no se edita.
     */
    @Transactional
    public Movimiento registrarSalidaDeCierre(PrestamoCierre cierre, Sku sku, int cantidad,
                                              TipoMovimiento tipo, Usuario usuario) {
        Valorizacion valor = valorizar(sku.getId(), -cantidad, null, false);

        return registrar(Movimiento.builder()
                .sku(sku)
                .tipo(tipo)
                .cantidad(-cantidad)
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .canalOrigen(tipo == TipoMovimiento.SALIDA_VENTA_PRESENCIAL
                        ? CanalOrigen.PRESENCIAL
                        : CanalOrigen.INTERNO)
                .prestamoCierre(cierre)
                .usuario(usuario)
                .ocurridoEn(OffsetDateTime.now())
                .build()).movimiento();
    }

    /**
     * US-12: one entry per line of a confirmed documento.
     *
     * <p>The movement is dated now and not on the document's fecha de emisión:
     * the running average is computed in the order the movements are written,
     * and back-dating an entry would slot it behind movements whose average was
     * already calculated without it. The emission date stays on the documento,
     * which is where it belongs.
     */
    @Transactional
    public Movimiento registrarEntradaDeCompra(LineaDoc linea, Usuario usuario) {
        Sku sku = skuRepository.bloquearParaConteo(linea.getSku().getId())
                .orElseThrow(() -> new NoEncontrado("No existe el SKU de una de las líneas."));

        Valorizacion valor = valorizar(sku.getId(), linea.getCantidad(), linea.getCostoUnitario(), true);

        return registrar(Movimiento.builder()
                .sku(sku)
                .tipo(TipoMovimiento.ENTRADA_COMPRA)
                .cantidad(linea.getCantidad())
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .canalOrigen(CanalOrigen.INTERNO)
                .lineaDoc(linea)
                .referencia(linea.getDocumento().getTipoDocumento() + " " + linea.getDocumento().getNumero())
                .usuario(usuario)
                .ocurridoEn(OffsetDateTime.now())
                .build()).movimiento();
    }

    /**
     * US-08: the count of a physical shelf against what the system has.
     *
     * <p>The difference is computed here and never taken from the request: the
     * operator counts a shelf, and between that and the form being sent a sale
     * may have moved the stock. What they send is what they saw; the system
     * decides what that means.
     *
     * <p>Only this SKU's row is locked, so counting one shelf never blocks the
     * rest of the inventory -- the count goes shelf by shelf.
     */
    @Transactional
    public ResultadoAjuste ajustarPorConteo(UUID skuId, AjustarPorConteoRequest peticion, Usuario usuario) {
        Sku sku = skuRepository.bloquearParaConteo(skuId)
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        long stockAnterior = stockDe(skuId);
        long diferencia = peticion.cantidadContada() - stockAnterior;

        if (diferencia == 0) {
            // US-08: "si la cantidad contada coincide con el stock registrado,
            // no se genera movimiento". A movement of zero would be a lie in
            // the ledger and the CHECK of V6 rejects it anyway.
            return new ResultadoAjuste(stockAnterior, peticion.cantidadContada(), 0, stockAnterior, null);
        }

        // US-10: units that appear have to say what they cost. Units that are
        // missing leave at the average in force, so nothing is asked for them.
        if (diferencia > 0 && peticion.costoUnitario() == null) {
            throw new ConflictoDeCatalogo("Contaste " + diferencia
                    + " unidad(es) de más. Indica su costo unitario para poder valorizarlas.");
        }

        Valorizacion valor = valorizar(skuId, diferencia, peticion.costoUnitario(), diferencia > 0);

        Movimiento ajuste = registrar(Movimiento.builder()
                .sku(sku)
                .tipo(TipoMovimiento.AJUSTE_CONTEO)
                .cantidad((int) diferencia)
                .costoUnitario(valor.costoUnitario())
                .costoPromedioResultante(valor.costoPromedio())
                .motivo(peticion.motivo().trim())
                .canalOrigen(CanalOrigen.INTERNO)
                .usuario(usuario)
                .ocurridoEn(OffsetDateTime.now())
                .build()).movimiento();

        return new ResultadoAjuste(stockAnterior, peticion.cantidadContada(), (int) diferencia,
                peticion.cantidadContada(), MovimientoResponse.recienCreado(ajuste));
    }

    /**
     * US-21: every stock change leaves through here.
     *
     * <p>The save and the evaluation travel together on purpose. Calling the
     * evaluation at each write site is what had already failed: the initial
     * count, the adjustment by count and the annulment all moved stock and told
     * no channel about it, because nobody remembered to add the line. A new
     * write path cannot skip it from here.
     *
     * <p>The flush is not decorative: the stock is summed in SQL over
     * {@code movimiento}, so without it the evaluation would price the shelf as
     * it was before this row.
     */
    private Registro registrar(Movimiento movimiento) {
        Movimiento guardado = movimientoRepository.saveAndFlush(movimiento);
        return new Registro(guardado,
                evaluacionPublicacion.evaluar(List.of(guardado.getSku().getId())));
    }

    /** Un movimiento y lo que su cambio le debe a cada canal. */
    private record Registro(Movimiento movimiento, List<CambioDePublicacion> cambios) {
    }

    /**
     * US-10: what this movement is worth and what the SKU's average becomes
     * after it. Every write above goes through here, so there is one place
     * where the valuation rule lives.
     *
     * @param revaloriza whether these units carry a cost INTO the average
     *                   (an entry, or the reversal of one) or merely leave at
     *                   the average in force (an exit, or the reversal of one)
     */
    private Valorizacion valorizar(UUID skuId, long cantidad, BigDecimal costoDeclarado, boolean revaloriza) {
        BigDecimal promedioPrevio = costoPromedioActual(skuId);

        if (!revaloriza) {
            // "Las salidas se valorizan al costo promedio vigente al momento
            // del movimiento": the cost is a fact recorded now, never read back
            // from today's average when the report is run months later.
            BigDecimal costo = costoDeclarado != null ? costoDeclarado : promedioPrevio;
            return new Valorizacion(costo, promedioPrevio);
        }

        long stockPrevio = stockDe(skuId);
        return new Valorizacion(costoDeclarado,
                CostoPromedio.alEntrar(stockPrevio, promedioPrevio, cantidad, costoDeclarado));
    }

    /**
     * US-10: the average in force, which is the one carried by the SKU's latest
     * movement. Nothing stores it on the SKU, for the same reason nothing
     * stores the stock.
     */
    @Transactional(readOnly = true)
    public BigDecimal costoPromedioActual(UUID skuId) {
        return movimientoRepository.costoPromedioActualPorSku(List.of(skuId)).stream()
                .map(fila -> (BigDecimal) fila[1])
                .findFirst()
                .orElse(null);
    }

    /** What a movement is worth and what it leaves the average at. */
    private record Valorizacion(BigDecimal costoUnitario, BigDecimal costoPromedio) {
    }

    /** Rule 1: the stock is the sum of the movements, computed on the spot. */
    @Transactional(readOnly = true)
    public long stockDe(UUID skuId) {
        return movimientoRepository.sumarCantidadPorSku(List.of(skuId)).stream()
                .map(fila -> ((Number) fila[1]).longValue())
                .findFirst()
                .orElse(0L);
    }

    /**
     * US-15: los movimientos del negocio, filtrables por motivo. Con un tope,
     * porque el libro solo crece y una pantalla no puede pedirlo entero.
     */
    @Transactional(readOnly = true)
    public List<MovimientoDeReporteResponse> reporte(TipoMovimiento tipo, int limite) {
        return movimientoRepository
                .reporte(tipo, org.springframework.data.domain.PageRequest.of(0, limite))
                .stream()
                .map(MovimientoDeReporteResponse::de)
                .toList();
    }

    /** US-09: counted versus pending, so the count can go shelf by shelf. */
    @Transactional(readOnly = true)
    public ProgresoConteo progresoDelConteo() {
        long total = skuRepository.count();
        long contados = movimientoRepository.contarSkusConInventarioInicial();
        return new ProgresoConteo(contados, total - contados);
    }

    @Transactional(readOnly = true)
    public boolean tieneInventarioInicial(UUID skuId) {
        return !movimientoRepository.inventarioInicialVivoDe(skuId).isEmpty();
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }
}
