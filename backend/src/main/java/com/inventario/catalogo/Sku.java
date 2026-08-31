package com.inventario.catalogo;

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

/**
 * The internal key of the system (rule 10). There is no stock column here and
 * no average cost column: stock is SUM(movimiento.cantidad) and the current
 * average cost is the value carried by the latest movimiento.
 */
@Entity
@Table(name = "sku")
@Getter
@Setter
@NoArgsConstructor
public class Sku extends EntidadAuditada {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @Column(name = "sku", nullable = false, length = 60)
    private String sku;

    /**
     * Scanning key, not an identity key. Indexed but NOT unique: US-02 warns
     * without blocking when two SKUs share a UPC, and US-16/US-31 require a
     * chooser when a scan matches several.
     */
    @Column(name = "upc", length = 20)
    private String upc;

    @Column(name = "variante_nombre", length = 60)
    private String varianteNombre;

    /** Null for a producto without variants. */
    @Column(name = "variante_valor", length = 120)
    private String varianteValor;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;
}
