package com.inventario.envio;

/**
 * US-21: the one place that talks to a platform.
 *
 * <p>Rule 6 lives in this interface's shape: it can publish stock and it cannot
 * read it. There is deliberately no {@code leerStock}, and adding one would be
 * the first step towards letting a platform overwrite the ledger.
 */
public interface ClienteDeCanal {

    /** The canal.codigo this client serves: WEB, FALABELLA or RIPLEY. */
    String codigo();

    /**
     * Whether this channel has credentials. A channel switched on without them
     * is a configuration mistake worth seeing, not something to hide.
     */
    boolean estaConfigurado();

    /**
     * Tell the platform how many units of {@code skuExterno} are available.
     *
     * @throws EnvioFallido if the platform refused it or could not be reached
     */
    void publicarStock(String skuExterno, int cantidad);
}
