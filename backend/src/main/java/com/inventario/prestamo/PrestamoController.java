package com.inventario.prestamo;

import com.inventario.common.NoEncontrado;
import com.inventario.prestamo.dto.CerrarPrestamoRequest;
import com.inventario.prestamo.dto.EstadoDeCuentaResponse;
import com.inventario.prestamo.dto.GuardarTerceroRequest;
import com.inventario.prestamo.dto.PrestamoResponse;
import com.inventario.prestamo.dto.RegistrarPrestamoRequest;
import com.inventario.prestamo.dto.TerceroResponse;
import com.inventario.seguridad.UsuarioAutenticado;
import com.inventario.usuario.Usuario;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * US-17, US-18 y US-19.
 *
 * <p>Prestar y cerrar mueven el inventario, así que son del operador. El estado
 * de cuenta lo lee también el consultor: US-19 lo pide desde ese rol.
 */
@RestController
@RequestMapping("/api")
public class PrestamoController {

    private final PrestamoService prestamoService;
    private final UsuarioRepository usuarioRepository;

    public PrestamoController(PrestamoService prestamoService, UsuarioRepository usuarioRepository) {
        this.prestamoService = prestamoService;
        this.usuarioRepository = usuarioRepository;
    }

    // --- terceros ---

    @GetMapping("/terceros")
    public List<TerceroResponse> terceros(@RequestParam(name = "q", required = false) String texto) {
        return prestamoService.listarTerceros(texto);
    }

    @PostMapping("/terceros")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public TerceroResponse crearTercero(@Valid @RequestBody GuardarTerceroRequest peticion) {
        return prestamoService.crearTercero(peticion);
    }

    /** US-19: todo lo pendiente con una persona o tienda. */
    @GetMapping("/terceros/{id}/estado-cuenta")
    public EstadoDeCuentaResponse estadoDeCuenta(@PathVariable UUID id) {
        return prestamoService.estadoDeCuenta(id);
    }

    // --- préstamos ---

    /** US-17: por defecto solo los pendientes, que es el listado que pide. */
    @GetMapping("/prestamos")
    public List<PrestamoResponse> listar(
            @RequestParam(name = "pendientes", defaultValue = "true") boolean pendientes) {
        return prestamoService.listar(pendientes);
    }

    @GetMapping("/prestamos/{id}")
    public PrestamoResponse ver(@PathVariable UUID id) {
        return prestamoService.ver(id);
    }

    @PostMapping("/prestamos")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public PrestamoService.ResultadoPrestamo registrar(
            @Valid @RequestBody RegistrarPrestamoRequest peticion,
            @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return prestamoService.registrar(peticion, usuario(autenticado));
    }

    /** US-18: devolución del mismo producto, otro a cambio, o pago en efectivo. */
    @PostMapping("/prestamos/{id}/cierres")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public PrestamoService.ResultadoPrestamo cerrar(
            @PathVariable UUID id,
            @Valid @RequestBody CerrarPrestamoRequest peticion,
            @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return prestamoService.cerrar(id, peticion, usuario(autenticado));
    }

    private Usuario usuario(UsuarioAutenticado autenticado) {
        return usuarioRepository.findById(autenticado.getId())
                .orElseThrow(() -> new NoEncontrado("La sesión ya no es válida."));
    }
}
