package com.inventario.publicacion;

import com.inventario.publicacion.dto.CanalResponse;
import com.inventario.publicacion.dto.GuardarCanalRequest;
import com.inventario.publicacion.dto.GuardarCanalesRequest;
import com.inventario.publicacion.dto.GuardarPublicacionRequest;
import com.inventario.publicacion.dto.PublicacionResponse;
import com.inventario.publicacion.dto.ResultadoEdicionRapida;
import com.inventario.publicacion.dto.ResultadoImportacion;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * US-20 y US-23.
 *
 * <p>US-20 está escrita desde el consultor ("como consultor, quiero decidir
 * cuánto se publica"), pero el tope decide lo que ven las plataformas, así que
 * escribirlo es del operador, como todo lo demás que mueve el negocio. El
 * consultor lee.
 */
@RestController
@RequestMapping("/api")
public class PublicacionController {

    private final PublicacionService publicacionService;

    public PublicacionController(PublicacionService publicacionService) {
        this.publicacionService = publicacionService;
    }

    @GetMapping("/canales")
    public List<CanalResponse> canales() {
        return publicacionService.listarCanales();
    }

    /** US-20: el tope por defecto del canal, y su comisión para US-25. */
    @PutMapping("/canales/{id}")
    @PreAuthorize("hasRole('OPERADOR')")
    public CanalResponse guardarCanal(@PathVariable UUID id,
                                      @Valid @RequestBody GuardarCanalRequest peticion) {
        return publicacionService.guardarCanal(id, peticion);
    }

    /** US-23: con {@code sinCodigo=true}, solo los que no se sincronizan. */
    @GetMapping("/canales/{id}/publicaciones")
    public List<PublicacionResponse> publicacionesDeCanal(
            @PathVariable UUID id,
            @RequestParam(name = "sinCodigo", defaultValue = "false") boolean sinCodigo) {
        return publicacionService.deCanal(id, sinCodigo);
    }

    /** US-23: cruza el catálogo exportado por la plataforma contra el nuestro. */
    @PostMapping("/canales/{id}/publicaciones/importar")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResultadoImportacion importar(@PathVariable UUID id,
                                         @RequestParam("archivo") MultipartFile archivo) {
        return publicacionService.importarCodigos(id, archivo);
    }

    /** Los tres canales de un SKU, con o sin fila de publicación todavía. */
    @GetMapping("/skus/{id}/publicaciones")
    public List<PublicacionResponse> publicacionesDeSku(@PathVariable UUID id) {
        return publicacionService.deSku(id);
    }

    /**
     * US-24: precio y cantidad de los tres canales desde una sola pantalla.
     * Solo viajan los canales que se tocaron.
     */
    @PutMapping("/skus/{id}/publicaciones")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResultadoEdicionRapida guardarCanales(@PathVariable UUID id,
                                                 @Valid @RequestBody GuardarCanalesRequest peticion) {
        return publicacionService.guardarCanales(id, peticion);
    }

    /** US-25: los productos ordenados por margen, opcionalmente de un canal. */
    @GetMapping("/margenes")
    public List<PublicacionResponse> margenes(
            @RequestParam(name = "canalId", required = false) UUID canalId) {
        return publicacionService.margenes(canalId);
    }

    @PutMapping("/skus/{skuId}/publicaciones/{canalId}")
    @PreAuthorize("hasRole('OPERADOR')")
    public PublicacionResponse guardar(@PathVariable UUID skuId,
                                       @PathVariable UUID canalId,
                                       @Valid @RequestBody GuardarPublicacionRequest peticion) {
        return publicacionService.guardar(skuId, canalId, peticion);
    }
}
