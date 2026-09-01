package com.inventario.publicacion;

/**
 * Regla 4: la cantidad publicada se CALCULA, nunca se guarda.
 *
 * <pre>
 * publicado = min(tope, stock_real - reserva)
 * </pre>
 *
 * <p>Aritmética pura y en un solo lugar a propósito. La pantalla de US-20
 * muestra este número y la evaluación de US-21 decide con él si hay que enviar
 * algo: si cada una lo calculara por su cuenta, el operador podría ver un valor
 * y el canal recibir otro.
 */
public final class CantidadPublicada {

    private CantidadPublicada() {
    }

    /**
     * @param tope    el del SKU en ese canal, o el del canal por defecto, o null
     *                si no hay ninguno
     * @param stock   el stock real, que es la suma de los movimientos
     * @param reserva las unidades que no se ofrecen
     */
    public static int calcular(Integer tope, long stock, int reserva) {
        long disponible = stock - reserva;

        // El tope es un techo y nunca un piso: sin tope se ofrece todo lo
        // disponible, jamás más.
        long calculada = tope == null ? disponible : Math.min(tope, disponible);

        // Un disponible negativo publica cero, no un número que ninguna
        // plataforma aceptaría.
        return (int) Math.max(0, calculada);
    }

    /** El tope que rige: el propio del SKU, si no el del canal. */
    public static Integer topeEfectivo(Integer topeDelSku, Integer topeDelCanal) {
        return topeDelSku != null ? topeDelSku : topeDelCanal;
    }
}
