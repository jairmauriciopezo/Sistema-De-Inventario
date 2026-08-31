package com.inventario.movimiento;

import com.inventario.catalogo.Sku;
import com.inventario.compras.LineaDoc;
import com.inventario.prestamo.Prestamo;
import com.inventario.prestamo.PrestamoCierre;
import com.inventario.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * The ledger. Rule 1: the stock of a SKU IS the algebraic sum of its
 * movements, so no stock column exists anywhere in this schema.
 *
 * <p>Rule 2, append-only, is enforced at three levels: this class exposes no
 * setters, Hibernate's {@link Immutable} makes it ignore updates, and a
 * {@code BEFORE UPDATE OR DELETE} trigger in V6 raises an exception. Only the
 * trigger is a real guarantee -- the other two are guard rails for anyone
 * writing code against this entity.
 *
 * <p>Correcting a movement means inserting an inverse row that points at the
 * original through {@link #movimientoAnulado}. There is no {@code anulado}
 * flag: setting one would be an update.
 */
@Entity
@Table(name = "movimiento")
@Immutable
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Movimiento {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku_id", nullable = false)
    private Sku sku;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 40)
    private TipoMovimiento tipo;

    /**
     * Signed, so that {@code SUM(cantidad)} is literally the definition of
     * stock. A positive quantity plus a separate sign column would make the
     * definition {@code SUM(cantidad * signo)} and depend on nobody ever
     * forgetting the factor.
     *
     * <p>An annulment row keeps the type of the original with the sign
     * inverted, so an annulled merma nets out against its merma in reports
     * grouped by type.
     */
    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "costo_unitario", precision = 12, scale = 2)
    private BigDecimal costoUnitario;

    /**
     * US-10: the weighted average cost AFTER applying this movement. Stored per
     * row rather than on the SKU, for the same reason stock is not stored: the
     * current cost is the value on the latest movement, and the evolution of
     * the cost over time comes for free.
     */
    @Column(name = "costo_promedio_resultante", precision = 12, scale = 2)
    private BigDecimal costoPromedioResultante;

    /** Required by US-08 on a count adjustment and by US-07 on an annulment. */
    @Column(name = "motivo", columnDefinition = "text")
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal_origen", nullable = false, length = 20)
    @Builder.Default
    private CanalOrigen canalOrigen = CanalOrigen.INTERNO;

    @Column(name = "referencia", length = 200)
    private String referencia;

    /**
     * Rule 3. Format {@code {canal}:{orden_externa}:{linea_externa}:{accion}}.
     * Uniqueness is guaranteed by a partial unique index, not by a service
     * check: two overlapping polls of US-26 would both see zero rows and both
     * insert, and nothing but the index serialises them.
     */
    @Column(name = "clave_idempotencia", length = 200)
    private String claveIdempotencia;

    /** US-07: set on the inverse row, never on the original. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "movimiento_anulado_id")
    private Movimiento movimientoAnulado;

    /** US-12: the documento line this entry came from. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linea_doc_id")
    private LineaDoc lineaDoc;

    /** US-17: the loan whose exit this is. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestamo_id")
    private Prestamo prestamo;

    /** US-18: the settlement whose entry this is. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestamo_cierre_id")
    private PrestamoCierre prestamoCierre;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    /** When it happened. US-09 records an initial inventory with its own date. */
    @Column(name = "ocurrido_en", nullable = false, updatable = false)
    private OffsetDateTime ocurridoEn;

    /** When it was written. */
    @Column(name = "creado_en", nullable = false, updatable = false)
    private OffsetDateTime creadoEn;

    @PrePersist
    void alPersistir() {
        OffsetDateTime ahora = OffsetDateTime.now();
        if (ocurridoEn == null) {
            ocurridoEn = ahora;
        }
        if (creadoEn == null) {
            creadoEn = ahora;
        }
    }

    @Override
    public boolean equals(Object otro) {
        if (this == otro) {
            return true;
        }
        if (!(otro instanceof Movimiento that)) {
            return false;
        }
        return id != null && Objects.equals(id, that.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
