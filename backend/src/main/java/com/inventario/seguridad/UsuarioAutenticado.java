package com.inventario.seguridad;

import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.Usuario;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The authenticated principal. Carries the usuario id because US-35 requires
 * every movement to be attributed to whoever produced it, and
 * {@code movimiento.usuario_id} is NOT NULL: from US-06 onwards the service
 * layer reads the id from here rather than trusting anything the client sends.
 */
public class UsuarioAutenticado implements UserDetails {

    private final UUID id;
    private final String username;
    private final String passwordHash;
    private final String nombre;
    private final RolUsuario rol;
    private final boolean activo;

    public UsuarioAutenticado(Usuario usuario) {
        this.id = usuario.getId();
        this.username = usuario.getUsername();
        this.passwordHash = usuario.getPasswordHash();
        this.nombre = usuario.getNombre();
        this.rol = usuario.getRol();
        this.activo = usuario.isActivo();
    }

    public UUID getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public RolUsuario getRol() {
        return rol;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // The ROLE_ prefix is what hasRole('OPERADOR') expects.
        return List.of(new SimpleGrantedAuthority("ROLE_" + rol.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    /** US-05 deactivates rather than deletes; a deactivated usuario cannot log in. */
    @Override
    public boolean isEnabled() {
        return activo;
    }
}
