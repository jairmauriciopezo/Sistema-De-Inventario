package com.inventario.catalogo;

import com.inventario.catalogo.dto.FiltroHistorial;
import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.catalogo.dto.SkuBusquedaResponse;
import com.inventario.catalogo.dto.SkuVentaResponse;
import com.inventario.movimiento.CanalOrigen;
import com.inventario.movimiento.TipoMovimiento;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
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

    /**
     * US-04 y US-36: el historial completo de un SKU, filtrable.
     *
     * <p>Lo leen los dos roles: rastrear una diferencia de stock no es
     * escribir, y quien tiene que entender qué pasó suele ser justamente quien
     * no puede tocar nada.
     */
    @GetMapping("/{id}/movimientos")
    public List<MovimientoResponse> historial(
            @PathVariable UUID id,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(name = "tipo", required = false) TipoMovimiento tipo,
            @RequestParam(name = "canal", required = false) CanalOrigen canal) {
        return consultaService.historial(id, new FiltroHistorial(desde, hasta, tipo, canal));
    }

    /** US-36: el mismo historial, con el mismo filtro, como archivo de Excel. */
    @GetMapping("/{id}/movimientos.xlsx")
    public ResponseEntity<byte[]> historialEnExcel(
            @PathVariable UUID id,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(name = "tipo", required = false) TipoMovimiento tipo,
            @RequestParam(name = "canal", required = false) CanalOrigen canal) {
        FiltroHistorial filtro = new FiltroHistorial(desde, hasta, tipo, canal);
        byte[] archivo = consultaService.historialEnExcel(id, filtro);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("historial-" + consultaService.codigoDeSku(id) + ".xlsx")
                                .build().toString())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(archivo);
    }
}
