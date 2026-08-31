package com.inventario.seguridad.dto;

import com.inventario.seguridad.UsuarioAutenticado;
import com.inventario.usuario.RolUsuario;

import java.util.UUID;

/** What the frontend needs to render the shell and hide what the rol forbids. */
public record UsuarioActualResponse(UUID id, String username, String nombre, RolUsuario rol) {

    public static UsuarioActualResponse de(UsuarioAutenticado usuario) {
        return new UsuarioActualResponse(
                usuario.getId(), usuario.getUsername(), usuario.getNombre(), usuario.getRol());
    }
}
