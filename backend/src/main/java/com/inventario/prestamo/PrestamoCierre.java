package com.inventario.prestamo;

import com.inventario.catalogo.Sku;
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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * US-18. One row per settlement event, so several partial closings can add up
 * to the loaned quantity. Which fields are required depends on tipoCierre and
 * is enforced by a CHECK constraint in V4.
 *
 * <p>The cap "closures may not exceed the loaned quantity" spans rows and is
 * therefore NOT expressible as a CHECK; it belongs to the service layer, with
 * {@code SELECT ... FOR UPDATE} on the prestamo row.
 */
@Entity
@Table(name = "prestamo_cierre")
@Getter
@Setter
@NoArgsConstructor
public class PrestamoCierre {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prestamo_id", nullable = false)
    private Prestamo prestamo;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cierre", nullable = false, length = 30)
    private TipoCierrePrestamo tipoCierre;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    /** DEVOLUCION_MISMO only. */
    @Enumerated(EnumType.STRING)
    @Column(name = "destino", length = 20)
    private DestinoDevolucion destino;

    /** ENTREGA_OTRO only. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_recibido_id")
    private Sku skuRecibido;

    /** ENTREGA_OTRO only. */
    @Column(name = "costo_recibido", precision = 12, scale = 2)
    private BigDecimal costoRecibido;

    /** PAGO_EFECTIVO only. */
    @Column(name = "monto_pagado", precision = 12, scale = 2)
    private BigDecimal montoPagado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private OffsetDateTime creadoEn;

    @PrePersist
    void alPersistir() {
        if (creadoEn == null) {
            creadoEn = OffsetDateTime.now();
        }
    }

    @Override
    public boolean equals(Object otro) {
        if (this == otro) {
            return true;
        }
        if (!(otro instanceof PrestamoCierre that)) {
            return false;
        }
        return id != null && Objects.equals(id, that.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
