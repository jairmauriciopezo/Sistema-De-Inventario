package com.inventario.catalogo;

import com.inventario.LimpiezaDeDatos;
import com.inventario.movimiento.CanalOrigen;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.movimiento.TipoMovimiento;
import com.inventario.publicacion.Canal;
import com.inventario.publicacion.CanalRepository;
import com.inventario.publicacion.Publicacion;
import com.inventario.publicacion.PublicacionRepository;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.Usuario;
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

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-04: consultar un producto. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class ConsultaApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private SkuRepository skuRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PublicacionRepository publicacionRepository;
    // Los canales los siembra la V7 y LimpiezaDeDatos no los borra: son datos
    // de referencia, no fixtures de un test.
    @Autowired private CanalRepository canalRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Usuario operador;
    private Producto aviator;
    private Sku aviatorNegro;
    private Sku aviatorAzul;

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        operador = SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        aviator = new Producto();
        aviator.setCodigo("P001");
        aviator.setNombre("Armazon Aviator");
        aviator.setMarca("RayBan");
        aviatorNegro = variante("ARM-AVI-NEG", "7501234567890", "negro");
        aviatorAzul = variante("ARM-AVI-AZU", "7501234567890", "azul");
        aviator.agregarSku(aviatorNegro);
        aviator.agregarSku(aviatorAzul);
        productoRepository.save(aviator);

        Producto wayfarer = new Producto();
        wayfarer.setCodigo("P002");
        wayfarer.setNombre("Armazon Wayfarer");
        wayfarer.setMarca("Oakley");
        Sku unico = new Sku();
        unico.setSku("ARM-WAY");
        unico.setUpc("7509999999999");
        wayfarer.agregarSku(unico);
        productoRepository.save(wayfarer);
    }

    private Sku variante(String codigo, String upc, String color) {
        Sku sku = new Sku();
        sku.setSku(codigo);
        sku.setUpc(upc);
        sku.setVarianteNombre("color");
        sku.setVarianteValor(color);
        return sku;
    }

    private Movimiento movimiento(Sku sku, TipoMovimiento tipo, int cantidad, BigDecimal costoPromedio,
                                  OffsetDateTime cuando) {
        return movimientoRepository.save(Movimiento.builder()
                .sku(sku).tipo(tipo).cantidad(cantidad)
                .costoPromedioResultante(costoPromedio)
                .canalOrigen(CanalOrigen.INTERNO)
                .usuario(operador)
                .ocurridoEn(cuando)
                .build());
    }

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    // --- Criterio 1: busqueda por nombre, SKU y UPC ------------------------

    @Test
    @DisplayName("sin texto devuelve el catalogo completo")
    void sinTexto() throws Exception {
        mockMvc.perform(get("/api/productos").session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("busca por nombre, sin distinguir mayusculas y por fragmento")
    void buscaPorNombre() throws Exception {
        // "Filtrando mientras se escribe": un fragmento tiene que bastar.
        mockMvc.perform(get("/api/productos").param("q", "wayf").session(sesion("consultor")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].codigo").value("P002"));
    }

    @Test
    @DisplayName("busca por SKU")
    void buscaPorSku() throws Exception {
        mockMvc.perform(get("/api/productos").param("q", "ARM-AVI-AZU").session(sesion("consultor")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].codigo").value("P001"));
    }

    @Test
    @DisplayName("un UPC compartido devuelve el producto una sola vez")
    void buscaPorUpcCompartido() throws Exception {
        // Regla 10: el UPC se repite entre variantes. El DISTINCT es lo que
        // evita que el producto salga duplicado por sus dos SKUs.
        mockMvc.perform(get("/api/productos").param("q", "7501234567890").session(sesion("consultor")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].skus.length()").value(2));
    }

    @Test
    @DisplayName("busca por marca y por codigo")
    void buscaPorMarcaYCodigo() throws Exception {
        MockHttpSession sesion = sesion("consultor");
        mockMvc.perform(get("/api/productos").param("q", "oakley").session(sesion))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/productos").param("q", "P001").session(sesion))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("una busqueda sin resultados devuelve lista vacia, no un error")
    void sinResultados() throws Exception {
        mockMvc.perform(get("/api/productos").param("q", "zzz-nada").session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // --- Criterios 2 y 3: la ficha y el stock por variante ------------------

    @Test
    @DisplayName("la ficha trae nombre, marca, SKU, UPC y una fila por variante")
    void fichaCompleta() throws Exception {
        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Armazon Aviator"))
                .andExpect(jsonPath("$.marca").value("RayBan"))
                .andExpect(jsonPath("$.skus.length()").value(2))
                .andExpect(jsonPath("$.skus[0].upc").value("7501234567890"))
                // La foto llega con US-03.
                .andExpect(jsonPath("$.fotoUrl").doesNotExist());
    }

    @Test
    @DisplayName("sin movimientos el stock es cero, no nulo ni un error")
    void stockCeroSinMovimientos() throws Exception {
        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                .andExpect(jsonPath("$.stockTotal").value(0))
                .andExpect(jsonPath("$.skus[0].stock").value(0))
                .andExpect(jsonPath("$.skus[0].costoPromedio").doesNotExist());
    }

    @Test
    @DisplayName("el stock de cada variante es la suma de SUS movimientos")
    void stockPorVariante() throws Exception {
        OffsetDateTime ahora = OffsetDateTime.now();
        movimiento(aviatorNegro, TipoMovimiento.INVENTARIO_INICIAL, 12, null, ahora.minusDays(3));
        movimiento(aviatorNegro, TipoMovimiento.SALIDA_MERMA, -2, null, ahora.minusDays(1));
        movimiento(aviatorAzul, TipoMovimiento.INVENTARIO_INICIAL, 5, null, ahora.minusDays(3));

        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                // Ordenados por variante_valor: azul, negro.
                .andExpect(jsonPath("$.skus[0].varianteValor").value("azul"))
                .andExpect(jsonPath("$.skus[0].stock").value(5))
                .andExpect(jsonPath("$.skus[1].varianteValor").value("negro"))
                .andExpect(jsonPath("$.skus[1].stock").value(10))
                .andExpect(jsonPath("$.stockTotal").value(15));
    }

    @Test
    @DisplayName("una anulacion neutraliza el movimiento en el stock")
    void anulacionNeutralizaElStock() throws Exception {
        OffsetDateTime ahora = OffsetDateTime.now();
        movimiento(aviatorNegro, TipoMovimiento.INVENTARIO_INICIAL, 10, null, ahora.minusDays(2));
        Movimiento merma = movimiento(aviatorNegro, TipoMovimiento.SALIDA_MERMA, -3, null, ahora.minusDays(1));

        movimientoRepository.save(Movimiento.builder()
                .sku(aviatorNegro).tipo(TipoMovimiento.SALIDA_MERMA).cantidad(3)
                .motivo("Se registro por error")
                .movimientoAnulado(merma)
                .canalOrigen(CanalOrigen.INTERNO).usuario(operador).ocurridoEn(ahora)
                .build());

        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                .andExpect(jsonPath("$.skus[1].stock").value(10));
    }

    @Test
    @DisplayName("el costo promedio actual es el del ultimo movimiento que lo trae")
    void costoPromedioActual() throws Exception {
        OffsetDateTime ahora = OffsetDateTime.now();
        movimiento(aviatorNegro, TipoMovimiento.ENTRADA_COMPRA, 10, new BigDecimal("45.00"), ahora.minusDays(5));
        movimiento(aviatorNegro, TipoMovimiento.ENTRADA_COMPRA, 10, new BigDecimal("52.50"), ahora.minusDays(1));
        // Un movimiento posterior sin costo no debe borrar el ultimo conocido.
        movimiento(aviatorNegro, TipoMovimiento.SALIDA_MERMA, -1, null, ahora);

        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                .andExpect(jsonPath("$.skus[1].costoPromedio").value(52.50));
    }

    @Test
    @DisplayName("la ficha lista los tres canales aunque el SKU no tenga precio en ninguno")
    void canalesSiempreVisibles() throws Exception {
        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                .andExpect(jsonPath("$.skus[0].canales.length()").value(3))
                .andExpect(jsonPath("$.skus[0].canales[0].precio").doesNotExist());
    }

    @Test
    @DisplayName("cuando hay publicacion, la ficha muestra su precio y su codigo externo")
    void precioPorCanal() throws Exception {
        Canal falabella = canalRepository.findAllByOrderByNombreAsc().stream()
                .filter(c -> c.getCodigo().equals("FALABELLA")).findFirst().orElseThrow();

        Publicacion publicacion = new Publicacion();
        publicacion.setSku(aviatorNegro);
        publicacion.setCanal(falabella);
        publicacion.setPrecio(new BigDecimal("189.90"));
        publicacion.setSkuExterno("FAL-9911");
        publicacionRepository.save(publicacion);

        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle").session(sesion("consultor")))
                .andExpect(jsonPath("$.skus[1].canales[?(@.canal == 'FALABELLA')].precio").value(189.90))
                .andExpect(jsonPath("$.skus[1].canales[?(@.canal == 'FALABELLA')].skuExterno").value("FAL-9911"));
    }

    // --- Criterio 4: historial de movimientos del SKU ----------------------

    @Test
    @DisplayName("sin movimientos el historial es una lista vacia")
    void historialVacio() throws Exception {
        mockMvc.perform(get("/api/skus/" + aviatorNegro.getId() + "/movimientos").session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("el historial sale del mas antiguo al mas reciente, con usuario y tipo")
    void historialOrdenado() throws Exception {
        OffsetDateTime ahora = OffsetDateTime.now();
        movimiento(aviatorNegro, TipoMovimiento.SALIDA_MERMA, -2, null, ahora.minusDays(1));
        movimiento(aviatorNegro, TipoMovimiento.INVENTARIO_INICIAL, 12, null, ahora.minusDays(5));

        mockMvc.perform(get("/api/skus/" + aviatorNegro.getId() + "/movimientos").session(sesion("consultor")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tipo").value("INVENTARIO_INICIAL"))
                .andExpect(jsonPath("$[0].cantidad").value(12))
                .andExpect(jsonPath("$[0].usuario").value("Usuario operador"))
                .andExpect(jsonPath("$[1].tipo").value("SALIDA_MERMA"))
                .andExpect(jsonPath("$[1].cantidad").value(-2));
    }

    @Test
    @DisplayName("el historial marca lo anulado y enlaza la anulacion con su original")
    void historialMarcaAnulados() throws Exception {
        OffsetDateTime ahora = OffsetDateTime.now();
        Movimiento merma = movimiento(aviatorNegro, TipoMovimiento.SALIDA_MERMA, -3, null, ahora.minusDays(1));
        movimientoRepository.save(Movimiento.builder()
                .sku(aviatorNegro).tipo(TipoMovimiento.SALIDA_MERMA).cantidad(3)
                .motivo("Se registro por error").movimientoAnulado(merma)
                .canalOrigen(CanalOrigen.INTERNO).usuario(operador).ocurridoEn(ahora)
                .build());

        mockMvc.perform(get("/api/skus/" + aviatorNegro.getId() + "/movimientos").session(sesion("consultor")))
                // Anulado se deriva de que exista la fila inversa: no hay bandera.
                .andExpect(jsonPath("$[0].anulado").value(true))
                .andExpect(jsonPath("$[0].anulaA").doesNotExist())
                .andExpect(jsonPath("$[1].anulado").value(false))
                .andExpect(jsonPath("$[1].anulaA").value(merma.getId().toString()))
                .andExpect(jsonPath("$[1].motivo").value(containsString("por error")));
    }

    @Test
    @DisplayName("el historial de un SKU no incluye movimientos de otro")
    void historialAislado() throws Exception {
        movimiento(aviatorNegro, TipoMovimiento.INVENTARIO_INICIAL, 12, null, OffsetDateTime.now());

        mockMvc.perform(get("/api/skus/" + aviatorAzul.getId() + "/movimientos").session(sesion("consultor")))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("un SKU que no existe responde 404")
    void skuInexistente() throws Exception {
        mockMvc.perform(get("/api/skus/" + UUID.randomUUID() + "/movimientos").session(sesion("consultor")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("sin sesion no se consulta nada")
    void sinSesion() throws Exception {
        mockMvc.perform(get("/api/productos/" + aviator.getId() + "/detalle"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/skus/" + aviatorNegro.getId() + "/movimientos"))
                .andExpect(status().isUnauthorized());
    }
}
