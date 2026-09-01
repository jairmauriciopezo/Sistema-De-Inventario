package com.inventario.compras;

import com.inventario.compras.dto.DocumentoResponse;
import com.inventario.compras.dto.GuardarProveedorRequest;
import com.inventario.compras.dto.ProveedorResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** US-14. Writing the supplier list belongs to the operador, like the catalogue. */
@RestController
@RequestMapping("/api/proveedores")
public class ProveedorController {

    private final ProveedorService proveedorService;

    public ProveedorController(ProveedorService proveedorService) {
        this.proveedorService = proveedorService;
    }

    @GetMapping
    public List<ProveedorResponse> listar() {
        return proveedorService.listar().stream()
                .map(p -> ProveedorResponse.de(p, proveedorService.tieneDocumentos(p.getId())))
                .toList();
    }

    @GetMapping("/{id}")
    public ProveedorResponse ver(@PathVariable UUID id) {
        Proveedor proveedor = proveedorService.buscar(id);
        return ProveedorResponse.de(proveedor, proveedorService.tieneDocumentos(id));
    }

    /** US-14: "se puede consultar el historial de documentos de un proveedor". */
    @GetMapping("/{id}/documentos")
    public List<DocumentoResponse> documentos(@PathVariable UUID id) {
        return proveedorService.documentosDe(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public ProveedorResponse crear(@Valid @RequestBody GuardarProveedorRequest peticion) {
        return ProveedorResponse.de(proveedorService.crear(peticion), false);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    public ProveedorResponse actualizar(@PathVariable UUID id,
                                        @Valid @RequestBody GuardarProveedorRequest peticion) {
        Proveedor proveedor = proveedorService.actualizar(id, peticion);
        return ProveedorResponse.de(proveedor, proveedorService.tieneDocumentos(id));
    }

    /** Only for a supplier that never had a document; otherwise US-14 says deactivate. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID id) {
        proveedorService.eliminar(id);
    }
}
