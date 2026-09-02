package com.inventario.envio;

import com.inventario.envio.dto.ResultadoReenvio;
import com.inventario.envio.dto.ResumenDeEnvios;
import com.inventario.publicacion.EvaluacionPublicacionService;
import com.inventario.publicacion.dto.CambioDePublicacion;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * US-22: la cola vista desde afuera.
 *
 * <p>Mirarla la pueden los dos roles: saber qué está desincronizado no es
 * escribir. Forzar un reenvío sí escribe en las plataformas, así que es del
 * operador.
 */
@RestController
@RequestMapping("/api")
public class EnvioController {

    private final EnvioService envioService;
    private final EvaluacionPublicacionService evaluacionPublicacion;

    public EnvioController(EnvioService envioService,
                           EvaluacionPublicacionService evaluacionPublicacion) {
        this.envioService = envioService;
        this.evaluacionPublicacion = evaluacionPublicacion;
    }

    @GetMapping("/envios")
    public ResumenDeEnvios resumen(@RequestParam(name = "limite", defaultValue = "50") int limite) {
        return envioService.resumen(Math.clamp(limite, 1, 200));
    }

    /** US-22: "forzar el reenvío de toda la cola pendiente". */
    @PostMapping("/envios/reenviar")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResultadoReenvio reenviarTodo() {
        int soltados = envioService.forzarLaCola();
        return new ResultadoReenvio(soltados, soltados == 0
                ? "No había nada esperando."
                : soltados + " envío(s) vuelven a la cola. Salen en la próxima pasada.");
    }

    /**
     * US-22: "forzar el reenvío de un SKU".
     *
     * <p>Reencola lo que el sistema calcula hoy para cada canal del SKU, aunque
     * el valor no haya cambiado: es exactamente lo que pide quien fuerza.
     */
    @PostMapping("/skus/{id}/reenviar")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResultadoReenvio reenviarSku(@PathVariable UUID id) {
        // Un canal sin código externo aparece en la evaluación pero no se
        // encola: la plataforma no conoce ese producto. Contarlo acá diría que
        // se reenviaron cosas que no se reenviaron.
        long encolados = evaluacionPublicacion.reencolar(List.of(id)).stream()
                .filter(cambio -> cambio.skuExterno() != null)
                .count();
        return new ResultadoReenvio((int) encolados, encolados == 0
                ? "Este SKU no tiene ningún canal activo con código externo."
                : encolados + " canal(es) vuelven a la cola.");
    }
}
