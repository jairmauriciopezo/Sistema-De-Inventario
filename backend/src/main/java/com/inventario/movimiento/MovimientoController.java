package com.inventario.movimiento;

import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.movimiento.dto.AjustarPorConteoRequest;
import com.inventario.movimiento.dto.AnularMovimientoRequest;
import com.inventario.movimiento.dto.ResultadoAjuste;
import com.inventario.movimiento.dto.ProgresoConteo;
import com.inventario.movimiento.dto.RegistrarInventarioInicialRequest;
import com.inventario.seguridad.UsuarioAutenticado;
import com.inventario.usuario.UsuarioRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * US-06, US-07 and US-09.
 *
 * <p>Only the operador writes movements, as US-35 requires. The user is read
 * from the session and never from the request body: every movement stays
 * attributed to whoever actually produced it.
 */
@RestController
@RequestMapping("/api")
public class MovimientoController {

    private final MovimientoService movimientoService;
    private final UsuarioRepository usuarioRepository;

    public MovimientoController(MovimientoService movimientoService,
                                UsuarioRepository usuarioRepository) {
        this.movimientoService = movimientoService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping("/skus/{id}/inventario-inicial")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimientoResponse inventarioInicial(@PathVariable UUID id,
                                                @Valid @RequestBody RegistrarInventarioInicialRequest peticion,
                                                @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return MovimientoResponse.recienCreado(
                movimientoService.registrarInventarioInicial(id, peticion, usuario(autenticado)));
    }

    @PostMapping("/movimientos/{id}/anular")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimientoResponse anular(@PathVariable UUID id,
                                     @Valid @RequestBody AnularMovimientoRequest peticion,
                                     @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return MovimientoResponse.recienCreado(
                movimientoService.anular(id, peticion.motivo(), usuario(autenticado)));
    }

    /** US-08: adjust one SKU against what was physically counted. */
    @PostMapping("/skus/{id}/ajuste-conteo")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResultadoAjuste ajustePorConteo(@PathVariable UUID id,
                                           @Valid @RequestBody AjustarPorConteoRequest peticion,
                                           @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return movimientoService.ajustarPorConteo(id, peticion, usuario(autenticado));
    }

    /** Readable by both roles: knowing what is left to count is not a write. */
    @GetMapping("/inventario-inicial/progreso")
    public ProgresoConteo progreso() {
        return movimientoService.progresoDelConteo();
    }

    /**
     * The real entity and not getReferenceById: the response is built after the
     * service transaction closes, and open-in-view is off on purpose, so a lazy
     * proxy would blow up on reading the name.
     */
    private com.inventario.usuario.Usuario usuario(UsuarioAutenticado autenticado) {
        return usuarioRepository.findById(autenticado.getId())
                .orElseThrow(() -> new com.inventario.common.NoEncontrado("La sesión ya no es válida."));
    }
}
