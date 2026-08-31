package com.inventario.catalogo;

import com.inventario.common.EntidadAuditada;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * US-01/US-05. Groups the SKUs that share producto_codigo, nombre and marca.
 * The three rendered image sizes live here because US-03 states that every
 * variant of a producto shares the same image.
 */
@Entity
@Table(name = "producto")
@Getter
@Setter
@NoArgsConstructor
public class Producto extends EntidadAuditada {

    @Column(name = "codigo", nullable = false, length = 60)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 200)
    private String nombre;

    @Column(name = "marca", length = 120)
    private String marca;

    @Column(name = "foto_original_url", length = 500)
    private String fotoOriginalUrl;

    @Column(name = "foto_1000_url", length = 500)
    private String foto1000Url;

    @Column(name = "foto_400_url", length = 500)
    private String foto400Url;

    /** US-05: a producto with movements is deactivated, never deleted. */
    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    @OneToMany(mappedBy = "producto", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Sku> skus = new ArrayList<>();

    public void agregarSku(Sku sku) {
        skus.add(sku);
        sku.setProducto(this);
    }
}
