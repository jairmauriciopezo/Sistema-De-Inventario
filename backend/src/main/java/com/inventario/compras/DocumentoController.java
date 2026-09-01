package com.inventario.compras;

import com.inventario.compras.dto.DocumentoResponse;
import com.inventario.compras.dto.AnularDocumentoRequest;
import com.inventario.compras.dto.GuardarDocumentoRequest;
import com.inventario.seguridad.UsuarioAutenticado;
import com.inventario.usuario.Usuario;
import com.inventario.usuario.UsuarioRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** US-11. Registering goods coming in belongs to the operador. */
@RestController
@RequestMapping("/api/documentos")
public class DocumentoController {

    private final DocumentoService documentoService;
    private final UsuarioRepository usuarioRepository;

    public DocumentoController(DocumentoService documentoService, UsuarioRepository usuarioRepository) {
        this.documentoService = documentoService;
        this.usuarioRepository = usuarioRepository;
    }

    @GetMapping
    public List<DocumentoResponse> listar() {
        return documentoService.listar();
    }

    @GetMapping("/{id}")
    public DocumentoResponse ver(@PathVariable UUID id) {
        return documentoService.ver(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentoResponse crear(@Valid @RequestBody GuardarDocumentoRequest peticion,
                                   @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return documentoService.crear(peticion, usuario(autenticado));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    public DocumentoResponse actualizar(@PathVariable UUID id,
                                        @Valid @RequestBody GuardarDocumentoRequest peticion,
                                        @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return documentoService.actualizar(id, peticion, usuario(autenticado));
    }

    /** US-12: recién aquí la mercadería entra al inventario. */
    @PostMapping("/{id}/confirmar")
    @PreAuthorize("hasRole('OPERADOR')")
    public DocumentoService.ResultadoConfirmacion confirmar(
            @PathVariable UUID id,
            @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return documentoService.confirmar(id, usuario(autenticado));
    }

    /** US-12: anular genera los movimientos inversos de todas las líneas. */
    @PostMapping("/{id}/anular")
    @PreAuthorize("hasRole('OPERADOR')")
    public DocumentoService.ResultadoConfirmacion anular(
            @PathVariable UUID id,
            @Valid @RequestBody AnularDocumentoRequest peticion,
            @AuthenticationPrincipal UsuarioAutenticado autenticado) {
        return documentoService.anular(id, peticion.motivo(), usuario(autenticado));
    }

    /** US-11: the scanned document. */
    @PostMapping("/{id}/archivo")
    @PreAuthorize("hasRole('OPERADOR')")
    public DocumentoResponse adjuntar(@PathVariable UUID id,
                                      @RequestParam("archivo") MultipartFile archivo) {
        return documentoService.adjuntar(id, archivo);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID id) {
        documentoService.eliminar(id);
    }

    private Usuario usuario(UsuarioAutenticado autenticado) {
        return usuarioRepository.findById(autenticado.getId())
                .orElseThrow(() -> new com.inventario.common.NoEncontrado("La sesión ya no es válida."));
    }
}
