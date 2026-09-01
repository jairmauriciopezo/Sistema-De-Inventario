package com.inventario.catalogo;

import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.catalogo.dto.SkuBusquedaResponse;
import com.inventario.catalogo.dto.SkuVentaResponse;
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

    /**
     * US-16: el código de barras escaneado. Devuelve una lista porque el UPC no
     * es único (regla 10): si cae más de un SKU, la pantalla exige elegir.
     */
    @GetMapping("/por-upc")
    public List<SkuVentaResponse> porUpc(@RequestParam("upc") String upc) {
        return consultaService.porUpc(upc);
    }

    /** US-16: el SKU elegido, con foto y stock para confirmar la venta. */
    @GetMapping("/{id}/venta")
    public SkuVentaResponse paraVenta(@PathVariable UUID id) {
        return consultaService.paraVenta(id);
    }

    @GetMapping("/{id}/movimientos")
    public List<MovimientoResponse> historial(@PathVariable UUID id) {
        return consultaService.historial(id);
    }
}
