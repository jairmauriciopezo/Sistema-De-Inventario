package com.inventario.compras;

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

@Entity
@Table(name = "linea_doc")
@Getter
@Setter
@NoArgsConstructor
public class LineaDoc extends EntidadAuditada {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "documento_id", nullable = false)
    private Documento documento;

    @Column(name = "numero_linea", nullable = false)
    private Integer numeroLinea;

    /**
     * Nullable on purpose: US-12 forbids CONFIRMING a documento whose lines have
     * no SKU, not drafting one. US-11 and US-34 both need the incomplete draft
     * to exist.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_id")
    private Sku sku;

    /** US-13: the code this supplier uses, fed back into the code memory. */
    @Column(name = "codigo_proveedor", length = 60)
    private String codigoProveedor;

    @Column(name = "descripcion_original", columnDefinition = "text")
    private String descripcionOriginal;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "costo_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal costoUnitario;
}
