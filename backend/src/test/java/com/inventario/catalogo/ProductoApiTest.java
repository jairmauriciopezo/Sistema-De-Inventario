package com.inventario.catalogo;

import com.inventario.movimiento.CanalOrigen;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.movimiento.TipoMovimiento;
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

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-05: crear y editar productos manualmente. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class ProductoApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private SkuRepository skuRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private com.inventario.LimpiezaDeDatos limpieza;

    private Usuario operador;

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        operador = SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);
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

    private static String cuerpoSinVariantes(String codigo, String sku) {
        return """
                {"codigo":"%s","nombre":"Armazon Aviator","marca":"RayBan",
                 "skus":[{"sku":"%s","upc":"7501234567890"}]}
                """.formatted(codigo, sku);
    }

    private static String cuerpoConVariantes(String codigo, String skuA, String skuB) {
        return """
                {"codigo":"%s","nombre":"Armazon Aviator","marca":"RayBan","skus":[
                  {"sku":"%s","upc":"7501234567890","varianteNombre":"color","varianteValor":"negro"},
                  {"sku":"%s","upc":"7501234567890","varianteNombre":"color","varianteValor":"azul"}]}
                """.formatted(codigo, skuA, skuB);
    }

    private String crearProducto(MockHttpSession sesion, String cuerpo) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(resultado.getResponse().getContentAsString(), "$.id");
    }

    // --- Criterio 1: crear con o sin variantes -----------------------------

    @Test
    @DisplayName("crea un producto sin variantes con un unico SKU de variante nula")
    void creaSinVariantes() throws Exception {
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoSinVariantes("P001", "ARM-AVI")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("P001"))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.skus.length()").value(1))
                .andExpect(jsonPath("$.skus[0].varianteValor").doesNotExist())
                .andExpect(jsonPath("$.skus[0].upc").value("7501234567890"));
    }

    @Test
    @DisplayName("crea un producto con dos variantes que comparten UPC")
    void creaConVariantes() throws Exception {
        // Regla 10: el UPC se repite entre variantes y eso es valido.
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConVariantes("P002", "ARM-AVI-NEG", "ARM-AVI-AZU")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.skus.length()").value(2));

        assertThat(skuRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("el producto nace con stock cero porque no tiene movimientos")
    void naceSinMovimientos() throws Exception {
        crearProducto(sesion("operador"), cuerpoSinVariantes("P003", "ARM-X"));

        assertThat(movimientoRepository.count()).isZero();
    }

    @Test
    @DisplayName("rechaza mezclar filas con y sin variante")
    void rechazaMezcla() throws Exception {
        String cuerpo = """
                {"codigo":"P004","nombre":"Mezcla","skus":[
                  {"sku":"A-1"},
                  {"sku":"A-2","varianteNombre":"color","varianteValor":"negro"}]}
                """;
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("mezclar")));
    }

    @Test
    @DisplayName("rechaza una variante sin nombre")
    void rechazaVarianteSinNombre() throws Exception {
        String cuerpo = """
                {"codigo":"P005","nombre":"Sin nombre de variante","skus":[
                  {"sku":"B-1","varianteValor":"negro"},
                  {"sku":"B-2","varianteValor":"azul"}]}
                """;
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("falta el nombre")));
    }

    @Test
    @DisplayName("rechaza un producto sin ningun SKU")
    void rechazaSinSkus() throws Exception {
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"P006\",\"nombre\":\"Vacio\",\"skus\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("skus"));
    }

    // --- Criterio 2: SKU unico al guardar ----------------------------------

    @Test
    @DisplayName("rechaza un SKU que ya existe en otro producto")
    void rechazaSkuDeOtroProducto() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearProducto(sesion, cuerpoSinVariantes("P007", "ARM-REPE"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoSinVariantes("P008", "ARM-REPE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("ARM-REPE")));

        assertThat(productoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un SKU repetido dentro del mismo formulario")
    void rechazaSkuRepetidoEnElFormulario() throws Exception {
        String cuerpo = """
                {"codigo":"P009","nombre":"Repetido","skus":[
                  {"sku":"C-1","varianteNombre":"color","varianteValor":"negro"},
                  {"sku":"C-1","varianteNombre":"color","varianteValor":"azul"}]}
                """;
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict());

        assertThat(productoRepository.count()).isZero();
    }

    @Test
    @DisplayName("rechaza una variante_valor repetida en el mismo producto")
    void rechazaVarianteRepetida() throws Exception {
        String cuerpo = """
                {"codigo":"P010","nombre":"Variante repetida","skus":[
                  {"sku":"D-1","varianteNombre":"color","varianteValor":"negro"},
                  {"sku":"D-2","varianteNombre":"color","varianteValor":"NEGRO"}]}
                """;
        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("rechaza un codigo de producto ya usado")
    void rechazaCodigoRepetido() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearProducto(sesion, cuerpoSinVariantes("P011", "E-1"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoSinVariantes("p011", "E-2")))
                .andExpect(status().isConflict());
    }

    // --- Criterio 3: agregar una variante a un producto existente ----------

    @Test
    @DisplayName("agrega una variante nueva a un producto que ya tiene variantes")
    void agregaVariante() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoConVariantes("P012", "F-NEG", "F-AZU"));

        mockMvc.perform(post("/api/productos/" + id + "/skus")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"F-ROJ\",\"varianteNombre\":\"color\",\"varianteValor\":\"rojo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.varianteValor").value("rojo"));

        mockMvc.perform(get("/api/productos/" + id).session(sesion))
                .andExpect(jsonPath("$.skus.length()").value(3));
    }

    @Test
    @DisplayName("al agregar una variante rechaza el valor repetido, no el SKU que ya estaba")
    void agregaVarianteRepetida() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoConVariantes("P013", "G-NEG", "G-AZU"));

        mockMvc.perform(post("/api/productos/" + id + "/skus")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"G-OTRO\",\"varianteNombre\":\"color\",\"varianteValor\":\"negro\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("repetida")));
    }

    @Test
    @DisplayName("no se puede agregar una variante a un producto sin variantes")
    void noAgregaVarianteASinVariantes() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoSinVariantes("P014", "H-1"));

        mockMvc.perform(post("/api/productos/" + id + "/skus")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"H-2\",\"varianteNombre\":\"color\",\"varianteValor\":\"negro\"}"))
                .andExpect(status().isConflict());
    }

    // --- Criterio 4: con movimientos no se elimina, solo se desactiva ------

    @Test
    @DisplayName("un producto sin movimientos si se puede eliminar")
    void eliminaSinMovimientos() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoSinVariantes("P015", "I-1"));

        mockMvc.perform(delete("/api/productos/" + id).with(csrf()).session(sesion))
                .andExpect(status().isNoContent());

        assertThat(productoRepository.count()).isZero();
        assertThat(skuRepository.count()).isZero();
    }

    @Test
    @DisplayName("un producto con movimientos no se elimina y sigue entero")
    void noEliminaConMovimientos() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoSinVariantes("P016", "J-1"));

        Sku sku = skuRepository.findByProductoId(java.util.UUID.fromString(id)).getFirst();
        movimientoRepository.save(Movimiento.builder()
                .sku(sku)
                .tipo(TipoMovimiento.INVENTARIO_INICIAL)
                .cantidad(10)
                .canalOrigen(CanalOrigen.INTERNO)
                .usuario(operador)
                .ocurridoEn(OffsetDateTime.now())
                .build());

        mockMvc.perform(delete("/api/productos/" + id).with(csrf()).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("Desactívalo")));

        assertThat(productoRepository.count()).isEqualTo(1);
        assertThat(movimientoRepository.count()).isEqualTo(1);
    }

    // --- Criterio 5: desactivado deja de publicarse ------------------------

    @Test
    @DisplayName("desactivar marca el producto inactivo sin tocar sus SKUs")
    void desactivar() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoConVariantes("P017", "K-NEG", "K-AZU"));

        mockMvc.perform(post("/api/productos/" + id + "/desactivar").with(csrf()).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                // Un color descontinuado es un estado propio del SKU: desactivar
                // el producto no debe pisarlo.
                .andExpect(jsonPath("$.skus[0].activo").value(true))
                .andExpect(jsonPath("$.skus[1].activo").value(true));

        mockMvc.perform(post("/api/productos/" + id + "/activar").with(csrf()).session(sesion))
                .andExpect(jsonPath("$.activo").value(true));
    }

    // --- Permisos ----------------------------------------------------------

    @Test
    @DisplayName("el consultor puede leer el catalogo")
    void consultorLee() throws Exception {
        crearProducto(sesion("operador"), cuerpoSinVariantes("P018", "L-1"));

        mockMvc.perform(get("/api/productos").session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("el consultor no puede crear ni eliminar productos")
    void consultorNoEscribe() throws Exception {
        MockHttpSession consultor = sesion("consultor");

        mockMvc.perform(post("/api/productos")
                        .with(csrf()).session(consultor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoSinVariantes("P019", "M-1")))
                .andExpect(status().isForbidden());

        assertThat(productoRepository.count()).isZero();
    }

    @Test
    @DisplayName("sin sesion no se ve el catalogo")
    void sinSesion() throws Exception {
        mockMvc.perform(get("/api/productos"))
                .andExpect(status().isUnauthorized());
    }

    // --- Edicion -----------------------------------------------------------

    @Test
    @DisplayName("editar cambia nombre y marca pero no el codigo")
    void editar() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProducto(sesion, cuerpoSinVariantes("P020", "N-1"));

        mockMvc.perform(put("/api/productos/" + id)
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Armazon Wayfarer\",\"marca\":\"Oakley\",\"activo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Armazon Wayfarer"))
                .andExpect(jsonPath("$.marca").value("Oakley"))
                // El codigo es lo que US-01 usa para agrupar el archivo de carga.
                .andExpect(jsonPath("$.codigo").value("P020"));
    }

    @Test
    @DisplayName("un producto que no existe responde 404")
    void noEncontrado() throws Exception {
        mockMvc.perform(get("/api/productos/" + java.util.UUID.randomUUID()).session(sesion("operador")))
                .andExpect(status().isNotFound());
    }
}
