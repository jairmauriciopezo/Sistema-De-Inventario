package com.inventario.usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    /**
     * Case-insensitive lookup, matching the {@code lower(username)} unique index
     * of V1. Looking up with the raw value would let "Mauricio" miss the row
     * stored as "mauricio" while the index still refuses to create a second one.
     */
    @Query("SELECT u FROM Usuario u WHERE lower(u.username) = lower(:username)")
    Optional<Usuario> buscarPorUsername(String username);
}
