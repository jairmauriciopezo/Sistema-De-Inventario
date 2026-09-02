package com.inventario.envio;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-21: el adaptador de WooCommerce, contra una tienda de mentira que habla
 * HTTP de verdad.
 *
 * <p>No toca ninguna tienda real: escribir stock en una tienda en producción no
 * es algo que una suite de tests deba poder hacer.
 */
class ClienteWooCommerceTest {

    private record Peticion(String metodo, String ruta, String consulta, String cuerpo, String autorizacion) {
    }

    private HttpServer servidor;
    private final List<Peticion> recibidas = new ArrayList<>();
    private String respuestaDeBusqueda = "[]";
    private int codigoDeBusqueda = 200;
    private ClienteWooCommerce cliente;

    @BeforeEach
    void levantarTienda() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/wp-json/wc/v3/products", intercambio -> {
            recibidas.add(new Peticion(
                    intercambio.getRequestMethod(),
                    intercambio.getRequestURI().getPath(),
                    intercambio.getRequestURI().getQuery(),
                    leer(intercambio),
                    intercambio.getRequestHeaders().getFirst("Authorization")));

            if ("GET".equals(intercambio.getRequestMethod())) {
                responder(intercambio, codigoDeBusqueda, respuestaDeBusqueda);
            } else {
                responder(intercambio, 200, "{\"id\":1}");
            }
        });
        servidor.start();

        WooCommerceProperties propiedades = new WooCommerceProperties();
        propiedades.setUrl("http://127.0.0.1:" + servidor.getAddress().getPort());
        propiedades.setConsumerKey("ck_prueba");
        propiedades.setConsumerSecret("cs_prueba");
        cliente = new ClienteWooCommerce(propiedades, RestClient.builder());
    }

    @AfterEach
    void bajarTienda() {
        servidor.stop(0);
    }

    private static String leer(HttpExchange intercambio) throws IOException {
        try (InputStream entrada = intercambio.getRequestBody()) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void responder(HttpExchange intercambio, int codigo, String cuerpo) throws IOException {
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(codigo, bytes.length);
        intercambio.getResponseBody().write(bytes);
        intercambio.close();
    }

    // --- casos --------------------------------------------------------------

    @Test
    @DisplayName("una variación se escribe bajo su producto padre")
    void laVariacionVaAlEndpointDeVariaciones() {
        respuestaDeBusqueda = """
                [{"id":45,"parent_id":12,"type":"variation","sku":"ARM-AVI-NEG","stock_quantity":99}]
                """;

        cliente.publicarStock("ARM-AVI-NEG", 4);

        assertThat(recibidas).hasSize(2);
        assertThat(recibidas.get(0).consulta()).contains("sku=ARM-AVI-NEG");
        Peticion escritura = recibidas.get(1);
        assertThat(escritura.metodo()).isEqualTo("PUT");
        assertThat(escritura.ruta()).isEqualTo("/wp-json/wc/v3/products/12/variations/45");
        assertThat(escritura.cuerpo()).isEqualTo("{\"manage_stock\":true,\"stock_quantity\":4}");
    }

    @Test
    @DisplayName("un producto simple se escribe directo")
    void elProductoSimpleVaAlEndpointDeProductos() {
        respuestaDeBusqueda = """
                [{"id":12,"parent_id":0,"type":"simple","sku":"LEN-MEN-STD"}]
                """;

        cliente.publicarStock("LEN-MEN-STD", 0);

        assertThat(recibidas.get(1).ruta()).isEqualTo("/wp-json/wc/v3/products/12");
        assertThat(recibidas.get(1).cuerpo()).contains("\"stock_quantity\":0");
    }

    @Test
    @DisplayName("regla 6: lo que la tienda dice de su stock no vuelve al sistema")
    void elStockDeLaTiendaNoSeLee() {
        // La tienda afirma 99. Se publica lo que calculó el sistema, y 99 no
        // entra a ninguna parte.
        respuestaDeBusqueda = """
                [{"id":45,"parent_id":12,"type":"variation","stock_quantity":99}]
                """;

        cliente.publicarStock("ARM-AVI-NEG", 4);

        assertThat(recibidas.get(1).cuerpo()).contains("\"stock_quantity\":4");
        assertThat(recibidas.get(1).cuerpo()).doesNotContain("99");
    }

    @Test
    @DisplayName("un código que la tienda no conoce dice cuál es")
    void sinCoincidenciaNoSeEscribeNada() {
        respuestaDeBusqueda = "[]";

        assertThatThrownBy(() -> cliente.publicarStock("NO-EXISTE", 3))
                .isInstanceOf(EnvioFallido.class)
                .hasMessageContaining("NO-EXISTE")
                .hasMessageContaining("código externo");

        assertThat(recibidas).hasSize(1);
    }

    @Test
    @DisplayName("dos productos con el mismo SKU no se publican a ciegas")
    void laAmbiguedadNoSeResuelveSola() {
        respuestaDeBusqueda = """
                [{"id":45,"parent_id":12,"type":"variation"},{"id":46,"parent_id":13,"type":"variation"}]
                """;

        assertThatThrownBy(() -> cliente.publicarStock("REPETIDO", 3))
                .isInstanceOf(EnvioFallido.class)
                .hasMessageContaining("más de un producto");

        assertThat(recibidas).hasSize(1);
    }

    @Test
    @DisplayName("un rechazo de la tienda llega con su código")
    void elRechazoSeCuenta() {
        codigoDeBusqueda = 401;
        respuestaDeBusqueda = "{\"message\":\"clave inválida\"}";

        assertThatThrownBy(() -> cliente.publicarStock("ARM-AVI-NEG", 3))
                .isInstanceOf(EnvioFallido.class)
                .hasMessageContaining("401");
    }

    @Test
    @DisplayName("las credenciales viajan como Basic y no en la URL")
    void lasCredencialesViajanEnLaCabecera() {
        respuestaDeBusqueda = """
                [{"id":12,"parent_id":0,"type":"simple"}]
                """;

        cliente.publicarStock("LEN-MEN-STD", 1);

        String esperado = "Basic " + Base64.getEncoder()
                .encodeToString("ck_prueba:cs_prueba".getBytes(StandardCharsets.UTF_8));
        assertThat(recibidas).allSatisfy(peticion -> {
            assertThat(peticion.autorizacion()).isEqualTo(esperado);
            // Una clave en la query se queda escrita en los logs del servidor.
            assertThat(String.valueOf(peticion.consulta())).doesNotContain("cs_prueba");
        });
    }

    @Test
    @DisplayName("sin credenciales el canal se declara no configurado")
    void sinCredencialesNoSeIntenta() {
        WooCommerceProperties vacias = new WooCommerceProperties();
        vacias.setUrl("http://127.0.0.1:1");
        assertThat(new ClienteWooCommerce(vacias, RestClient.builder()).estaConfigurado()).isFalse();
    }
}
