package com.inventario.catalogo;

import com.inventario.catalogo.dto.ActualizarProductoRequest;
import com.inventario.catalogo.dto.CrearProductoRequest;
import com.inventario.catalogo.dto.CrearSkuRequest;
import com.inventario.catalogo.dto.ProductoDetalleResponse;
import com.inventario.catalogo.dto.ProductoResponse;
import com.inventario.catalogo.dto.SkuResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * US-05. Writing the catalogue belongs to the operador: the roles table gives
 * the consultor stock, reports, prices and published quantities, and creating
 * products is not among them. Reading is open to anyone signed in.
 */
@RestController
@RequestMapping("/api/productos")
public class ProductoController {

    private final ProductoService productoService;
    private final ConsultaService consultaService;

    public ProductoController(ProductoService productoService, ConsultaService consultaService) {
        this.productoService = productoService;
        this.consultaService = consultaService;
    }

    /** US-04: with no text this is the plain listing; with text, the search. */
    @GetMapping
    public List<ProductoResponse> listar(@RequestParam(name = "q", required = false) String texto) {
        return consultaService.buscar(texto).stream().map(ProductoResponse::de).toList();
    }

    /** What US-05's edit form needs: the producto and its SKUs, nothing derived. */
    @GetMapping("/{id}")
    public ProductoResponse ver(@PathVariable UUID id) {
        return ProductoResponse.de(productoService.buscar(id));
    }

    /** US-04: the ficha -- stock, average cost and price per channel included. */
    @GetMapping("/{id}/detalle")
    public ProductoDetalleResponse detalle(@PathVariable UUID id) {
        return consultaService.detalle(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductoResponse crear(@Valid @RequestBody CrearProductoRequest peticion) {
        return ProductoResponse.de(productoService.crear(peticion));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    public ProductoResponse actualizar(@PathVariable UUID id,
                                       @Valid @RequestBody ActualizarProductoRequest peticion) {
        return ProductoResponse.de(productoService.actualizar(id, peticion));
    }

    @PostMapping("/{id}/skus")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public SkuResponse agregarSku(@PathVariable UUID id,
                                  @Valid @RequestBody CrearSkuRequest peticion) {
        return SkuResponse.de(productoService.agregarSku(id, peticion));
    }

    @PostMapping("/{id}/desactivar")
    @PreAuthorize("hasRole('OPERADOR')")
    public ProductoResponse desactivar(@PathVariable UUID id) {
        return ProductoResponse.de(productoService.cambiarActivo(id, false));
    }

    @PostMapping("/{id}/activar")
    @PreAuthorize("hasRole('OPERADOR')")
    public ProductoResponse activar(@PathVariable UUID id) {
        return ProductoResponse.de(productoService.cambiarActivo(id, true));
    }

    /** Only for a producto that never moved; otherwise US-05 demands deactivating. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID id) {
        productoService.eliminar(id);
    }
}
