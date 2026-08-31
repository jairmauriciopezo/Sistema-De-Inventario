package com.inventario.compras;

import com.inventario.catalogo.Sku;
import com.inventario.common.EntidadAuditada;
import com.inventario.usuario.Usuario;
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
 * US-13. One (proveedor, codigo) pair resolves to exactly one SKU; a correction
 * REPLACES the previous relation rather than adding a second row. The same SKU
 * may however be reachable through several supplier codes.
 */
@Entity
@Table(name = "mapeo_codigo_proveedor")
@Getter
@Setter
@NoArgsConstructor
public class MapeoCodigoProveedor extends EntidadAuditada {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private Proveedor proveedor;

    @Column(name = "codigo_proveedor", nullable = false, length = 60)
    private String codigoProveedor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku_id", nullable = false)
    private Sku sku;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;
}
