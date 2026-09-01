package com.inventario.compras;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProveedorRepository extends JpaRepository<Proveedor, UUID> {

    Optional<Proveedor> findByRuc(String ruc);

    List<Proveedor> findAllByOrderByRazonSocialAsc();
}
