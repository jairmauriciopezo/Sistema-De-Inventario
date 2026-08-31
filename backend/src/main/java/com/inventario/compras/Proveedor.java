package com.inventario.compras;

import com.inventario.common.EntidadAuditada;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** US-14. RUC is unique; a proveedor with documents is deactivated, not deleted. */
@Entity
@Table(name = "proveedor")
@Getter
@Setter
@NoArgsConstructor
public class Proveedor extends EntidadAuditada {

    @Column(name = "razon_social", nullable = false, length = 200)
    private String razonSocial;

    @Column(name = "ruc", nullable = false, length = 11)
    private String ruc;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;
}
