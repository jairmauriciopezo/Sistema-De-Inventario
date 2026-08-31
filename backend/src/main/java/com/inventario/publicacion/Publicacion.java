package com.inventario.publicacion;

import com.inventario.catalogo.Sku;
import com.inventario.common.EntidadAuditada;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * What one SKU looks like on one channel.
 *
 * <p>Rule 4: the published quantity is CALCULATED as
 * {@code min(tope, stockReal - reserva)} and is never stored. There is
 * therefore no {@code cantidadPublicada} field here on purpose.
 */
@Entity
@Table(name = "publicacion")
@Getter
@Setter
@NoArgsConstructor
public class Publicacion extends EntidadAuditada {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku_id", nullable = false)
    private Sku sku;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "canal_id", nullable = false)
    private Canal canal;

    /**
     * Rule 11 / US-23: the code the platform uses. Null means the SKU is not
     * synchronised with this channel yet and must be reported as such.
     */
    @Column(name = "sku_externo", length = 120)
    private String skuExterno;

    /** Null falls back to {@link Canal#getTopePorDefecto()} (US-20). */
    @Column(name = "tope")
    private Integer tope;

    @Column(name = "reserva", nullable = false)
    private Integer reserva = 0;

    @Column(name = "precio", precision = 12, scale = 2)
    private BigDecimal precio;

    /**
     * Bookkeeping for rule 5, not the published quantity: the last value this
     * system pushed to the platform. It answers "what did we last say", so that
     * an unchanged calculated value sends nothing.
     */
    @Column(name = "ultima_cantidad_enviada")
    private Integer ultimaCantidadEnviada;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;
}
