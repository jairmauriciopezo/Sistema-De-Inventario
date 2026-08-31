package com.inventario.carga;

import java.util.Arrays;
import java.util.List;

/**
 * The official import template of US-01.
 *
 * <p>The backlog names the template without defining it, so it is defined here
 * and the system emits it as a real .xlsx: every column below is demanded by an
 * acceptance criterion of US-01 or US-02.
 *
 * <p>Channel prices are deliberately absent. The proposal mentions them as
 * homework for the business, but no criterion of US-01 or US-02 asks for them;
 * they are set in US-24.
 */
public enum ColumnaPlantilla {

    /** Rows sharing this value are grouped under one producto (US-01). */
    PRODUCTO_CODIGO("producto_codigo", true),
    /** Must match across every row of a producto_codigo (US-02). */
    NOMBRE("nombre", true),
    /** Must match across every row of a producto_codigo (US-02). */
    MARCA("marca", false),
    /** One per row; may not repeat (US-02). */
    SKU("sku", true),
    /** May repeat between variants; only warns (US-02, rule 10). */
    UPC("upc", false),
    VARIANTE_NOMBRE("variante_nombre", false),
    /** May not repeat inside a producto_codigo (US-02). */
    VARIANTE_VALOR("variante_valor", false),
    /** Must exist inside the images ZIP when present (US-02). */
    FOTO_ARCHIVO("foto_archivo", false),

    // The channel prices the business already keeps in its own spreadsheet.
    // They land as publicacion rows carrying a price and nothing else: the cap,
    // the published quantity and the push to the platforms are E5.
    PRECIO_WEB("precio_web", false),
    PRECIO_FALABELLA("precio_falabella", false),
    PRECIO_RIPLEY("precio_ripley", false);

    private final String encabezado;
    private final boolean obligatoria;

    ColumnaPlantilla(String encabezado, boolean obligatoria) {
        this.encabezado = encabezado;
        this.obligatoria = obligatoria;
    }

    public String encabezado() {
        return encabezado;
    }

    public boolean esObligatoria() {
        return obligatoria;
    }

    public static List<ColumnaPlantilla> todas() {
        return Arrays.asList(values());
    }

    /** The canal codigo a price column feeds, or null when it is not one. */
    public String canal() {
        return switch (this) {
            case PRECIO_WEB -> "WEB";
            case PRECIO_FALABELLA -> "FALABELLA";
            case PRECIO_RIPLEY -> "RIPLEY";
            default -> null;
        };
    }

    public static List<ColumnaPlantilla> precios() {
        return List.of(PRECIO_WEB, PRECIO_FALABELLA, PRECIO_RIPLEY);
    }
}
