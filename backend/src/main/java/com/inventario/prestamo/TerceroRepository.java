package com.inventario.prestamo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TerceroRepository extends JpaRepository<Tercero, UUID> {

    List<Tercero> findAllByOrderByNombreAsc();

    /** Parcial en la base: dos personas distintas pueden llamarse igual. */
    Optional<Tercero> findByDocumentoIdentidad(String documentoIdentidad);

    @Query("SELECT t FROM Tercero t WHERE lower(t.nombre) LIKE lower(concat('%', :texto, '%')) ORDER BY t.nombre")
    List<Tercero> buscar(String texto);
}
