package com.inventario.movimiento;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.publicacion.Canal;
import com.inventario.publicacion.CanalRepository;
import com.inventario.publicacion.Publicacion;
import com.inventario.publicacion.PublicacionRepository;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-15 (salida manual con motivo) y US-16 (venta presencial rápida). */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-salidas")
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class SalidaApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private CanalRepository canalRepository;
    @Autowired private PublicacionRepository publicacionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;
    private Sku azul;

    /** Regla 10: el UPC se repite entre variantes a propósito. */
    private static final String UPC_COMPARTIDO = "7501234567890";

    @BeforeEach
    void sembrar() throws Exception {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        producto.setMarca("RayBan");
        producto.setFoto400Url("/api/archivos/p001-400.jpg");
        negro = new Sku();
        negro.setSku("ARM-AVI-NEG");
        negro.setUpc(UPC_COMPARTIDO);
        negro.setVarianteNombre("color");
        negro.setVarianteValor("negro");
        azul = new Sku();
        azul.setSku("ARM-AVI-AZU");
        azul.setUpc(UPC_COMPARTIDO);
        azul.setVarianteNombre("color");
        azul.setVarianteValor("azul");
        producto.agregarSku(negro);
        producto.agregarSku(azul);
        productoRepository.save(producto);

        contar(sesion("operador"), negro, 10);
    }

    // --- ayudas -------------------------------------------------------------

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private void contar(MockHttpSession sesion, Sku sku, int cantidad) throws Exception {
        mockMvc.perform(post("/api/skus/" + sku.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":%d,\"costoUnitario\":40.00}".formatted(cantidad)))
                .andExpect(status().isCreated());
    }

    private MvcResult salida(MockHttpSession sesion, Sku sku, String tipo, int cantidad) throws Exception {
        return mockMvc.perform(post("/api/skus/" + sku.getId() + "/salida")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"%s\",\"cantidad\":%d}".formatted(tipo, cantidad)))
                .andReturn();
    }

    private long stockDe(Sku sku) {
        return movimientoRepository.sumarCantidadPorSku(List.of(sku.getId())).stream()
                .map(fila -> ((Number) fila[1]).longValue()).findFirst().orElse(0L);
    }

    // --- US-15: salida manual con motivo -------------------------------------

    @Test
    @DisplayName("los cuatro motivos de salida son tipos de movimiento, no una columna aparte")
    void losMotivosSonTipos() {
        // Así "filtrar por motivo" es un filtro indexado y no hay dos campos que
        // puedan contradecirse.
        assertThat(TipoMovimiento.valueOf("SALIDA_VENTA_PRESENCIAL")).isNotNull();
        assertThat(TipoMovimiento.valueOf("SALIDA_PRESTAMO")).isNotNull();
        assertThat(TipoMovimiento.valueOf("SALIDA_MERMA")).isNotNull();
        assertThat(TipoMovimiento.valueOf("SALIDA_USO_INTERNO")).isNotNull();
    }

    @Test
    @DisplayName("una merma descuenta el stock y queda con canal interno")
    void merma() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_MERMA\",\"cantidad\":3,\"nota\":\"Armazón quebrado\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.movimiento.tipo").value("SALIDA_MERMA"))
                .andExpect(jsonPath("$.movimiento.cantidad").value(-3))
                .andExpect(jsonPath("$.movimiento.canalOrigen").value("INTERNO"))
                .andExpect(jsonPath("$.movimiento.motivo").value("Armazón quebrado"))
                .andExpect(jsonPath("$.stockResultante").value(7));

        assertThat(stockDe(negro)).isEqualTo(7);
    }

    @Test
    @DisplayName("el uso interno también descuenta")
    void usoInterno() throws Exception {
        salida(sesion("operador"), negro, "SALIDA_USO_INTERNO", 2);
        assertThat(stockDe(negro)).isEqualTo(8);
    }

    @Test
    @DisplayName("el motivo es obligatorio")
    void motivoObligatorio() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":3}"))
                .andExpect(status().isBadRequest());

        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("no se permite una salida mayor al stock disponible")
    void noMasQueElStock() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_MERMA\",\"cantidad\":11}"))
                .andExpect(status().isConflict())
                // El operador tiene el producto en la mano: el mensaje dice contra qué está.
                .andExpect(jsonPath("$.mensaje", containsString("quedan 10")));

        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("sacar exactamente todo el stock sí se permite")
    void hastaElUltimo() throws Exception {
        salida(sesion("operador"), negro, "SALIDA_VENTA_PRESENCIAL", 10);
        assertThat(stockDe(negro)).isZero();
    }

    @Test
    @DisplayName("el préstamo no sale por acá: necesita un tercero")
    void elPrestamoNoSalePorAca() throws Exception {
        // US-17 abre un préstamo pendiente con su tercero. Una SALIDA_PRESTAMO
        // suelta sería un préstamo que nadie puede cobrar ni cerrar.
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_PRESTAMO\",\"cantidad\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("su propia pantalla")));

        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("un tipo de entrada no se acepta como salida")
    void unaEntradaNoEsSalida() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ENTRADA_COMPRA\",\"cantidad\":1}"))
                .andExpect(status().isConflict());

        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("un consultor no registra salidas")
    void consultorNoSaca() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_MERMA\",\"cantidad\":1}"))
                .andExpect(status().isForbidden());

        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("US-10: la salida se valoriza al promedio vigente y no lo mueve")
    void seValorizaAlPromedio() throws Exception {
        salida(sesion("operador"), negro, "SALIDA_MERMA", 3);

        Movimiento salida = movimientoRepository.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.SALIDA_MERMA)
                .findFirst().orElseThrow();

        assertThat(salida.getCostoUnitario()).isEqualByComparingTo("40.00");
        assertThat(salida.getCostoPromedioResultante()).isEqualByComparingTo("40.00");
    }

    @Test
    @DisplayName("la salida dispara la evaluación de publicación")
    void disparaLaPublicacion() throws Exception {
        Canal canal = canalRepository.findAll().getFirst();
        canal.setActivo(true);
        canalRepository.save(canal);

        Publicacion publicacion = new Publicacion();
        publicacion.setSku(negro);
        publicacion.setCanal(canal);
        publicacion.setSkuExterno("EXT-NEG");
        publicacion.setReserva(0);
        publicacion.setUltimaCantidadEnviada(10);
        publicacionRepository.save(publicacion);

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_VENTA_PRESENCIAL\",\"cantidad\":4}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicacion.length()").value(1))
                .andExpect(jsonPath("$.publicacion[0].cantidadEnviada").value(10))
                .andExpect(jsonPath("$.publicacion[0].cantidadCalculada").value(6));
    }

    @Test
    @DisplayName("el reporte filtra los movimientos por motivo")
    void reporteFiltraPorMotivo() throws Exception {
        MockHttpSession sesion = sesion("operador");
        salida(sesion, negro, "SALIDA_MERMA", 2);
        salida(sesion, negro, "SALIDA_USO_INTERNO", 1);
        salida(sesion, negro, "SALIDA_MERMA", 1);

        mockMvc.perform(get("/api/movimientos?tipo=SALIDA_MERMA").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tipo").value("SALIDA_MERMA"))
                .andExpect(jsonPath("$[0].producto").value("Armazón Aviator"));

        // Sin filtro entra todo, incluido el inventario inicial.
        mockMvc.perform(get("/api/movimientos").session(sesion))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    @DisplayName("un consultor sí puede leer el reporte")
    void consultorLeeElReporte() throws Exception {
        mockMvc.perform(get("/api/movimientos").session(sesion("consultor")))
                .andExpect(status().isOk());
    }

    // --- US-16: venta presencial rápida --------------------------------------

    @Test
    @DisplayName("la venta presencial queda con canal de origen presencial")
    void ventaPresencial() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_VENTA_PRESENCIAL\",\"cantidad\":1}"))
                .andExpect(status().isCreated())
                // No lo manda el cliente: se deriva del tipo, así que la pantalla
                // de US-15 y la de US-16 no pueden discrepar.
                .andExpect(jsonPath("$.movimiento.canalOrigen").value("PRESENCIAL"));
    }

    @Test
    @DisplayName("un UPC compartido devuelve las dos variantes para que se elija")
    void upcCompartido() throws Exception {
        // Regla 10: el UPC está indexado pero no es único.
        mockMvc.perform(get("/api/skus/por-upc?upc=" + UPC_COMPARTIDO).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-AZU"))
                .andExpect(jsonPath("$[1].sku").value("ARM-AVI-NEG"));
    }

    @Test
    @DisplayName("el escaneo trae foto, nombre y stock para confirmar")
    void loQueLaPantallaMuestra() throws Exception {
        mockMvc.perform(get("/api/skus/por-upc?upc=" + UPC_COMPARTIDO).session(sesion("operador")))
                .andExpect(jsonPath("$[?(@.sku=='ARM-AVI-NEG')].producto").value("Armazón Aviator"))
                .andExpect(jsonPath("$[?(@.sku=='ARM-AVI-NEG')].fotoUrl").value("/api/archivos/p001-400.jpg"))
                .andExpect(jsonPath("$[?(@.sku=='ARM-AVI-NEG')].stock").value(10))
                .andExpect(jsonPath("$[?(@.sku=='ARM-AVI-NEG')].variante").value("color: negro"));
    }

    @Test
    @DisplayName("un UPC que no existe devuelve vacío, no un error")
    void upcDesconocido() throws Exception {
        mockMvc.perform(get("/api/skus/por-upc?upc=0000000000000").session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("el SKU elegido se puede pedir solo, con su stock del momento")
    void skuParaVenta() throws Exception {
        MockHttpSession sesion = sesion("operador");
        salida(sesion, negro, "SALIDA_VENTA_PRESENCIAL", 4);

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/venta").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("ARM-AVI-NEG"))
                .andExpect(jsonPath("$.stock").value(6));
    }

    @Test
    @DisplayName("una variante sin stock no se puede vender aunque comparta el UPC")
    void varianteSinStock() throws Exception {
        // El azul nunca se contó: comparte el código de barras pero no hay.
        mockMvc.perform(post("/api/skus/" + azul.getId() + "/salida")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_VENTA_PRESENCIAL\",\"cantidad\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("quedan 0")));
    }
}
