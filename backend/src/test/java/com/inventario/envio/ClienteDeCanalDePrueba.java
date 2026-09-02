package com.inventario.envio;

import java.util.ArrayList;
import java.util.List;

/**
 * A platform that does not exist, so the tests can drive US-21 without writing
 * stock into anyone's real store.
 */
public class ClienteDeCanalDePrueba implements ClienteDeCanal {

    public record Llamada(String skuExterno, int cantidad) {
    }

    private final String codigo;
    public final List<Llamada> llamadas = new ArrayList<>();
    public boolean configurado = true;
    public String falloConMensaje;

    public ClienteDeCanalDePrueba(String codigo) {
        this.codigo = codigo;
    }

    @Override
    public String codigo() {
        return codigo;
    }

    @Override
    public boolean estaConfigurado() {
        return configurado;
    }

    @Override
    public void publicarStock(String skuExterno, int cantidad) {
        if (falloConMensaje != null) {
            throw new EnvioFallido(falloConMensaje);
        }
        llamadas.add(new Llamada(skuExterno, cantidad));
    }

    public void reiniciar() {
        llamadas.clear();
        configurado = true;
        falloConMensaje = null;
    }
}
