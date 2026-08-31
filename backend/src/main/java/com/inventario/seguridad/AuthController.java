package com.inventario.seguridad;

import com.inventario.seguridad.dto.CredencialesRequest;
import com.inventario.seguridad.dto.UsuarioActualResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
    }

    @PostMapping("/login")
    public UsuarioActualResponse login(@Valid @RequestBody CredencialesRequest credenciales,
                                       HttpServletRequest request,
                                       HttpServletResponse response) {
        Authentication autenticacion;
        try {
            autenticacion = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            credenciales.username(), credenciales.password()));
        } catch (AuthenticationException ex) {
            // One message for every failure: wrong password, unknown username
            // and deactivated usuario are indistinguishable from outside.
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
        }

        // Session fixation defence. Authenticating from a controller bypasses
        // the filter chain's session fixation strategy, so it is done by hand:
        // an id that already existed may have been planted by an attacker and
        // must not survive the privilege change. When there is no session yet
        // -- the usual case on a first login -- there is nothing to fixate and
        // changeSessionId() would throw, so a fresh one is created instead.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        } else {
            request.getSession(true);
        }

        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(autenticacion);
        SecurityContextHolder.setContext(contexto);
        securityContextRepository.saveContext(contexto, request, response);

        return UsuarioActualResponse.de((UsuarioAutenticado) autenticacion.getPrincipal());
    }

    /** Lets the SPA rehydrate on reload without keeping the identity client-side. */
    @GetMapping("/me")
    public UsuarioActualResponse actual(Authentication autenticacion) {
        return UsuarioActualResponse.de((UsuarioAutenticado) autenticacion.getPrincipal());
    }

    /**
     * Declared so the route is documented and authenticated; the actual logout
     * is performed by Spring Security's filter before reaching this method.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        // no-op
    }
}
