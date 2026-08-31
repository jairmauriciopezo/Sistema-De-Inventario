package com.inventario.prestamo;

import com.inventario.common.EntidadAuditada;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * US-17/US-19. The person or shop a loan is made to. Created inline from the
 * loan screen, which is why documentoIdentidad is optional.
 */
@Entity
@Table(name = "tercero")
@Getter
@Setter
@NoArgsConstructor
public class Tercero extends EntidadAuditada {

    @Column(name = "nombre", nullable = false, length = 200)
    private String nombre;

    /** Unique when present; two different people may share a name. */
    @Column(name = "documento_identidad", length = 20)
    private String documentoIdentidad;

    @Column(name = "telefono", length = 30)
    private String telefono;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;
}
