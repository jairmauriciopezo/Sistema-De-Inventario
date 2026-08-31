package com.inventario.catalogo;

import com.inventario.catalogo.dto.MovimientoResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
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

    @GetMapping("/{id}/movimientos")
    public List<MovimientoResponse> historial(@PathVariable UUID id) {
        return consultaService.historial(id);
    }
}
