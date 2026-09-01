package com.inventario.catalogo;

import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.catalogo.dto.SkuBusquedaResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * US-04: the complete movement history of a SKU. Reading only -- both roles may
 * consult it, and nothing here can write to the ledger.
 */
@RestController
@RequestMapping("/api/skus")
public class SkuController {

    private final ConsultaService consultaService;

    public SkuController(ConsultaService consultaService) {
        this.consultaService = consultaService;
    }

    /**
     * US-11: picking a SKU for a document line. Flat and by text, because the
     * producto-shaped listing of US-04 makes that two clicks deep.
     */
    @GetMapping
    public List<SkuBusquedaResponse> buscar(@RequestParam(name = "q", required = false) String texto) {
        return consultaService.buscarSkus(texto).stream().map(SkuBusquedaResponse::de).toList();
    }

    @GetMapping("/{id}/movimientos")
    public List<MovimientoResponse> historial(@PathVariable UUID id) {
        return consultaService.historial(id);
    }
}
