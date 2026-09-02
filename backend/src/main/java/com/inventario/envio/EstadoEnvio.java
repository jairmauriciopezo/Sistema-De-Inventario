package com.inventario.envio;

/** US-21: where one outbound message stands. */
public enum EstadoEnvio {

    /** Owed to the platform and not attempted yet. */
    PENDIENTE,

    /** The platform acknowledged it. Only this state writes ultimaCantidadEnviada. */
    ENVIADO,

    /**
     * The attempt failed. US-21 does not retry: the retry schedule and the
     * manual resend are US-22. What keeps the system from lying meanwhile is
     * that a failure leaves ultimaCantidadEnviada untouched, so the next
     * movement re-enqueues the value the channel is still owed.
     */
    FALLIDO
}
