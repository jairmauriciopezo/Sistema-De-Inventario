package com.inventario.publicacion;

import com.inventario.common.EntidadAuditada;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Configuration of a sales channel. Seeded inactive by V7 so that nothing
 * attempts to synchronise before E5 exists.
 *
 * <p>Note this is NOT the same thing as {@code movimiento.canal_origen}: that
 * column is an immutable historical fact and is kept as a plain value so that
 * editing a row here can never rewrite the past.
 */
@Entity
@Table(name = "canal")
@Getter
@Setter
@NoArgsConstructor
public class Canal extends EntidadAuditada {

    /** WEB, FALABELLA or RIPLEY. */
    @Column(name = "codigo", nullable = false, length = 20)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 60)
    private String nombre;

    /** US-25: the commission this channel charges. */
    @Column(name = "comision_porcentaje", nullable = false, precision = 5, scale = 2)
    private BigDecimal comisionPorcentaje = BigDecimal.ZERO;

    /** US-20: cap applied to SKUs without one of their own. */
    @Column(name = "tope_por_defecto")
    private Integer topePorDefecto;

    @Column(name = "activo", nullable = false)
    private boolean activo = false;
}
