package com.inventario.publicacion;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CanalRepository extends JpaRepository<Canal, UUID> {

    List<Canal> findAllByOrderByNombreAsc();
}
