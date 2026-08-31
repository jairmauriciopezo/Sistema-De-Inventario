package com.inventario.movimiento;

import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.movimiento.dto.ProgresoConteo;
import com.inventario.movimiento.dto.RegistrarInventarioInicialRequest;
import com.inventario.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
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

    private final MovimientoRepository movimientoRepository;
    private final SkuRepository skuRepository;

    public MovimientoService(MovimientoRepository movimientoRepository, SkuRepository skuRepository) {
        this.movimientoRepository = movimientoRepository;
        this.skuRepository = skuRepository;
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

        return movimientoRepository.save(Movimiento.builder()
                .sku(sku)
                .tipo(TipoMovimiento.INVENTARIO_INICIAL)
                .cantidad(peticion.cantidad())
                .canalOrigen(CanalOrigen.INTERNO)
                .referencia(limpiar(peticion.referencia()))
                .usuario(usuario)
                .ocurridoEn(cuando)
                .build());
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

        return movimientoRepository.save(Movimiento.builder()
                .sku(original.getSku())
                .tipo(original.getTipo())
                // Inverted, so the pair nets to zero in the stock and in any
                // report grouped by tipo.
                .cantidad(-original.getCantidad())
                // The origin of the original, for the same reason.
                .canalOrigen(original.getCanalOrigen())
                .motivo(motivo.trim())
                .movimientoAnulado(original)
                .referencia(original.getReferencia())
                .usuario(usuario)
                // Today, not the original's date: the correction happened now,
                // and the ledger reads in the order things were decided.
                .ocurridoEn(OffsetDateTime.now())
                .build());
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
