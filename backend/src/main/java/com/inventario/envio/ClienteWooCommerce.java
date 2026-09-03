package com.inventario.envio;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * US-21: the WEB channel, against the WooCommerce REST API v3.
 *
 * <p>Rule 6 in practice: this class reads the store only to find out WHICH
 * product a code refers to. It never reads stock back into the system -- the
 * {@code stock_quantity} that comes in the lookup response is deliberately
 * ignored, and there is no method here that could return it.
 *
 * <p>The external code is the SKU as WooCommerce knows it (rule 11: each
 * channel keeps its own). Every SKU of this catalogue is a variation of a
 * variable product, so the lookup reports which product it landed on and the
 * update goes to the variation endpoint when that is what it is.
 */
@Component
@EnableConfigurationProperties(WooCommerceProperties.class)
// Sin tienda configurada no hay cliente. El envío entonces falla diciendo que
// el canal no tiene credenciales, que es la verdad, en vez de intentar hablar
// con una URL vacía. En los tests, además, deja el código WEB libre para el
// cliente de mentira.
// La condición mira que la URL no esté VACÍA, no solo que exista: con
// `${WOO_URL:}` la propiedad siempre existe, con valor "".
@org.springframework.boot.autoconfigure.condition.ConditionalOnExpression(
        "!'${inventario.canales.woocommerce.url:}'.isEmpty()")
public class ClienteWooCommerce implements ClienteDeCanal {

    private final WooCommerceProperties propiedades;
    private final RestClient http;

    public ClienteWooCommerce(WooCommerceProperties propiedades, RestClient.Builder builder) {
        this.propiedades = propiedades;
        this.http = builder
                .requestFactory(fabrica())
                .defaultHeader(HttpHeaders.AUTHORIZATION, autorizacion(propiedades))
                .build();
    }

    @Override
    public String codigo() {
        return "WEB";
    }

    @Override
    public boolean estaConfigurado() {
        return propiedades.completo();
    }

    @Override
    public void publicarStock(String skuExterno, int cantidad) {
        JsonNode producto = buscar(skuExterno);
        escribir(rutaDe(producto, skuExterno), cantidad, skuExterno);
    }

    /**
     * Resolves the code to one product. Anything other than exactly one match
     * is a configuration problem worth naming: US-23 assigns these codes, and a
     * code that matches nothing or two things cannot be published blindly.
     */
    private JsonNode buscar(String skuExterno) {
        JsonNode respuesta = llamar(() -> http.get()
                .uri(propiedades.getUrl() + "/wp-json/wc/v3/products?sku={sku}&per_page=2", skuExterno)
                .retrieve()
                .body(JsonNode.class), skuExterno);

        if (respuesta == null || !respuesta.isArray() || respuesta.isEmpty()) {
            throw new EnvioFallido("La tienda no tiene ningún producto con el SKU " + skuExterno
                    + ". Revisa el código externo de este canal.");
        }
        if (respuesta.size() > 1) {
            throw new EnvioFallido("La tienda tiene más de un producto con el SKU " + skuExterno
                    + ". No se publica nada hasta saber cuál es.");
        }
        return respuesta.get(0);
    }

    /**
     * A variation carries its parent, and its stock lives under the parent's
     * endpoint. A simple product is updated directly.
     */
    private String rutaDe(JsonNode producto, String skuExterno) {
        int id = producto.path("id").asInt();
        if (id == 0) {
            throw new EnvioFallido("La tienda respondió sin id para el SKU " + skuExterno + ".");
        }

        int padre = producto.path("parent_id").asInt();
        boolean esVariacion = padre > 0 || "variation".equals(producto.path("type").asText());
        if (!esVariacion) {
            return propiedades.getUrl() + "/wp-json/wc/v3/products/" + id;
        }
        if (padre == 0) {
            throw new EnvioFallido("El SKU " + skuExterno
                    + " es una variación y la tienda no dijo de qué producto. No se publica a ciegas.");
        }
        return propiedades.getUrl() + "/wp-json/wc/v3/products/" + padre + "/variations/" + id;
    }

    private void escribir(String ruta, int cantidad, String skuExterno) {
        // manage_stock viaja siempre: si el producto tenía el control de stock
        // apagado, escribir la cantidad sola no cambia lo que ve el comprador.
        llamar(() -> http.put()
                .uri(ruta)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"manage_stock\":true,\"stock_quantity\":" + cantidad + "}")
                .retrieve()
                .body(JsonNode.class), skuExterno);
    }

    /** One place to turn an HTTP failure into something readable in the panel. */
    private JsonNode llamar(java.util.function.Supplier<JsonNode> peticion, String skuExterno) {
        try {
            return peticion.get();
        } catch (RestClientResponseException fallo) {
            throw new EnvioFallido("La tienda respondió " + fallo.getStatusCode().value()
                    + " para el SKU " + skuExterno + ".", fallo);
        } catch (ResourceAccessException fallo) {
            // getMessage() de Spring trae la URL entera y la excepción anidada.
            // En el panel de US-22 lo lee una persona, así que va la causa.
            throw new EnvioFallido("No se pudo llegar a la tienda: "
                    + fallo.getMostSpecificCause().getMessage(), fallo);
        }
    }

    private static org.springframework.http.client.ClientHttpRequestFactory fabrica() {
        org.springframework.boot.web.client.ClientHttpRequestFactorySettings ajustes =
                org.springframework.boot.web.client.ClientHttpRequestFactorySettings.DEFAULTS
                        .withConnectTimeout(Duration.ofSeconds(5))
                        // Una tienda lenta no puede colgar al trabajador: los
                        // envíos que siguen en la cola también tienen que salir.
                        .withReadTimeout(Duration.ofSeconds(15));
        return org.springframework.boot.web.client.ClientHttpRequestFactories.get(ajustes);
    }

    /**
     * Over HTTPS WooCommerce takes the key and secret as HTTP Basic. The header
     * is built once and never logged.
     */
    private static String autorizacion(WooCommerceProperties propiedades) {
        String credenciales = propiedades.getConsumerKey() + ":" + propiedades.getConsumerSecret();
        return "Basic " + Base64.getEncoder()
                .encodeToString(credenciales.getBytes(StandardCharsets.UTF_8));
    }
}
