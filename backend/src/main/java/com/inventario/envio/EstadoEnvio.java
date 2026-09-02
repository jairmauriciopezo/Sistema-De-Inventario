package com.inventario.envio;

/** US-21: where one outbound message stands. */
public enum EstadoEnvio {

    /** Owed to the platform and not attempted yet. */
    PENDIENTE,

    /** The platform acknowledged it. Only this state writes ultimaCantidadEnviada. */
    ENVIADO,

    /**
     * US-22: the attempts ran out. The message stops on its own and waits for a
     * person, which is the point -- a queue that never gives up is a queue
     * nobody ever looks at.
     *
     * <p>A failure never writes ultimaCantidadEnviada, so the channel still
     * owes this value and the next movement re-queues it.
     */
    FALLIDO
}
