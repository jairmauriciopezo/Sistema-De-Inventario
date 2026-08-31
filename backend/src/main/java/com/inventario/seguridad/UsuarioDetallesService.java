package com.inventario.seguridad;

import com.inventario.usuario.UsuarioRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UsuarioDetallesService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    public UsuarioDetallesService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        return usuarioRepository.buscarPorUsername(username)
                .map(UsuarioAutenticado::new)
                // Deliberately the same message whether the usuario does not
                // exist or the password is wrong: telling them apart would let
                // anyone enumerate valid usernames.
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
    }
}
