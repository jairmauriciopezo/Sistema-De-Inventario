package com.inventario.envio;

import java.time.Duration;

/**
 * US-22: "reintento automático de espera creciente".
 *
 * <p>Five attempts spanning about five hours. A short platform outage resolves
 * itself; a long one reaches the panel the same day, while somebody is still
 * around to do something about it. An unbounded retry would never reach the
 * panel at all, and a SKU could sit out of sync for weeks with nobody looking.
 */
public final class EsperaDeReintento {

    private static final Duration[] ESPERAS = {
            Duration.ofMinutes(1),
            Duration.ofMinutes(5),
            Duration.ofMinutes(15),
            Duration.ofHours(1),
            Duration.ofHours(4),
    };

    public static final int INTENTOS = ESPERAS.length;

    private EsperaDeReintento() {
    }

    /**
     * How long to wait after the attempt numbered {@code intentos}.
     *
     * @param intentos attempts already spent, counting the one that just failed
     * @return the wait, or null when there is nothing left to wait for
     */
    public static Duration despuesDe(int intentos) {
        if (intentos < 1 || intentos >= INTENTOS) {
            return null;
        }
        return ESPERAS[intentos - 1];
    }

    /** US-22: whether this message has run out of attempts. */
    public static boolean agotado(int intentos) {
        return intentos >= INTENTOS;
    }
}
