package com.inventario.compras;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.movimiento.MovimientoRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-14 (proveedores) y US-11 (documento de ingreso en borrador). */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-compras")
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class ComprasApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private ProveedorRepository proveedorRepository;
    @Autowired private DocumentoRepository documentoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        negro = new Sku();
        negro.setSku("ARM-AVI-NEG");
        negro.setUpc("7501234567890");
        producto.agregarSku(negro);
        productoRepository.save(producto);
    }

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private String crearProveedor(MockHttpSession sesion, String razon, String ruc) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/proveedores")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"%s\",\"ruc\":\"%s\",\"activo\":true}".formatted(razon, ruc)))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    private String cuerpoDocumento(String proveedorId, String numero, String lineas) {
        return """
                {"proveedorId":"%s","tipoDocumento":"GUIA","numero":"%s",
                 "fechaEmision":"2026-08-20","lineas":[%s]}
                """.formatted(proveedorId, numero, lineas);
    }

    private String lineaCon(String skuId, int cantidad, String costo) {
        String sku = skuId == null ? "null" : "\"" + skuId + "\"";
        return """
                {"skuId":%s,"cantidad":%d,"costoUnitario":%s,"codigoProveedor":"AV-NEG"}
                """.formatted(sku, cantidad, costo);
    }

    private String crearDocumento(MockHttpSession sesion, String cuerpo) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    // --- US-14: proveedores -------------------------------------------------

    @Test
    @DisplayName("registra razón social y RUC")
    void creaProveedor() throws Exception {
        mockMvc.perform(post("/api/proveedores")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Óptica Mayorista SAC\",\"ruc\":\"20512345678\",\"activo\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.razonSocial").value("Óptica Mayorista SAC"))
                .andExpect(jsonPath("$.ruc").value("20512345678"))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.tieneDocumentos").value(false));
    }

    @Test
    @DisplayName("el RUC es único y el mensaje dice de quién es")
    void rucUnico() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");

        mockMvc.perform(post("/api/proveedores")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Otra SAC\",\"ruc\":\"20512345678\",\"activo\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("Óptica Mayorista SAC")));

        assertThat(proveedorRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("un RUC que no son 11 dígitos se rechaza")
    void rucMalFormado() throws Exception {
        mockMvc.perform(post("/api/proveedores")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Óptica\",\"ruc\":\"123\",\"activo\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("ruc"));
    }

    @Test
    @DisplayName("editar deja cambiar el RUC salvo que sea de otro")
    void editaProveedor() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String uno = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        crearProveedor(sesion, "Lentes del Sur", "20599999999");

        // Su propio RUC no choca consigo mismo.
        mockMvc.perform(put("/api/proveedores/" + uno)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Óptica Mayorista EIRL\",\"ruc\":\"20512345678\",\"activo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.razonSocial").value("Óptica Mayorista EIRL"));

        mockMvc.perform(put("/api/proveedores/" + uno)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Óptica\",\"ruc\":\"20599999999\",\"activo\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("un proveedor sin documentos sí se elimina")
    void eliminaSinDocumentos() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");

        mockMvc.perform(delete("/api/proveedores/" + id).with(csrf()).session(sesion))
                .andExpect(status().isNoContent());

        assertThat(proveedorRepository.count()).isZero();
    }

    @Test
    @DisplayName("un proveedor con documentos no se elimina, se desactiva")
    void noEliminaConDocumentos() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String id = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        crearDocumento(sesion, cuerpoDocumento(id, "G001-100", lineaCon(negro.getId().toString(), 6, "45.00")));

        mockMvc.perform(delete("/api/proveedores/" + id).with(csrf()).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("Desactívalo")));

        mockMvc.perform(put("/api/proveedores/" + id)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Óptica Mayorista SAC\",\"ruc\":\"20512345678\",\"activo\":false}"))
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.tieneDocumentos").value(true));
    }

    @Test
    @DisplayName("se consulta el historial de documentos de un proveedor")
    void historialDelProveedor() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String uno = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        String otro = crearProveedor(sesion, "Lentes del Sur", "20599999999");
        crearDocumento(sesion, cuerpoDocumento(uno, "G001-100", lineaCon(negro.getId().toString(), 6, "45.00")));
        crearDocumento(sesion, cuerpoDocumento(uno, "G001-101", ""));
        crearDocumento(sesion, cuerpoDocumento(otro, "G002-1", ""));

        mockMvc.perform(get("/api/proveedores/" + uno + "/documentos").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("el consultor lee proveedores pero no los escribe")
    void permisosProveedor() throws Exception {
        crearProveedor(sesion("operador"), "Óptica Mayorista SAC", "20512345678");
        MockHttpSession consultor = sesion("consultor");

        mockMvc.perform(get("/api/proveedores").session(consultor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/proveedores")
                        .with(csrf()).session(consultor).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"No\",\"ruc\":\"20500000001\",\"activo\":true}"))
                .andExpect(status().isForbidden());
    }

    // --- US-11: documento de ingreso ---------------------------------------

    @Test
    @DisplayName("crea el documento en borrador con sus líneas y NO toca el stock")
    void creaBorrador() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-100",
                                lineaCon(negro.getId().toString(), 6, "45.00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.lineas.length()").value(1))
                .andExpect(jsonPath("$.lineas[0].sku").value("ARM-AVI-NEG"))
                .andExpect(jsonPath("$.lineas[0].cantidad").value(6))
                .andExpect(jsonPath("$.lineas[0].subtotal").value(270.00))
                .andExpect(jsonPath("$.total").value(270.00));

        // En borrador no afecta el stock: la entrada nace al confirmar (US-12).
        assertThat(movimientoRepository.count()).isZero();
    }

    @Test
    @DisplayName("una línea puede quedar sin SKU en borrador y se reporta")
    void lineaSinSku() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-100", lineaCon(null, 6, "45.00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lineas[0].skuId").doesNotExist())
                // US-12 usará esto para negarse a confirmar.
                .andExpect(jsonPath("$.lineasSinSku").value(1));
    }

    @Test
    @DisplayName("no se admiten dos documentos con el mismo número para el mismo proveedor")
    void numeroRepetido() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        crearDocumento(sesion, cuerpoDocumento(proveedor, "G001-100", ""));

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-100", "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("G001-100")));

        assertThat(documentoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("el mismo número en otro proveedor sí se admite")
    void mismoNumeroOtroProveedor() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String uno = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        String otro = crearProveedor(sesion, "Lentes del Sur", "20599999999");
        crearDocumento(sesion, cuerpoDocumento(uno, "G001-100", ""));

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(otro, "G001-100", "")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("editar un borrador reemplaza sus líneas")
    void editaBorrador() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        String id = crearDocumento(sesion, cuerpoDocumento(proveedor, "G001-100",
                lineaCon(negro.getId().toString(), 6, "45.00")));

        mockMvc.perform(put("/api/documentos/" + id)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-100",
                                lineaCon(negro.getId().toString(), 10, "42.50"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lineas.length()").value(1))
                .andExpect(jsonPath("$.lineas[0].cantidad").value(10))
                .andExpect(jsonPath("$.total").value(425.00));
    }

    @Test
    @DisplayName("una cantidad de cero o un costo negativo se rechazan")
    void lineasInvalidas() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-100",
                                lineaCon(negro.getId().toString(), 0, "45.00"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-101",
                                lineaCon(negro.getId().toString(), 5, "-1.00"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("se adjunta el escaneado y queda servible")
    void adjuntaEscaneado() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        String id = crearDocumento(sesion, cuerpoDocumento(proveedor, "G001-100", ""));

        MvcResult adjunto = mockMvc.perform(multipart("/api/documentos/" + id + "/archivo")
                        .file(new MockMultipartFile("archivo", "guia.pdf", "application/pdf",
                                "%PDF-1.4 contenido".getBytes()))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivoUrl").value(containsString("/api/archivos/documentos/")))
                .andReturn();

        String url = com.jayway.jsonpath.JsonPath.read(
                adjunto.getResponse().getContentAsString(), "$.archivoUrl");
        mockMvc.perform(get(url).session(sesion))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Content-Type", "application/pdf"));
    }

    @Test
    @DisplayName("un adjunto que no es PDF ni imagen se rechaza")
    void adjuntoInvalido() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String proveedor = crearProveedor(sesion, "Óptica Mayorista SAC", "20512345678");
        String id = crearDocumento(sesion, cuerpoDocumento(proveedor, "G001-100", ""));

        mockMvc.perform(multipart("/api/documentos/" + id + "/archivo")
                        .file(new MockMultipartFile("archivo", "guia.docx",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "no".getBytes()))
                        .with(csrf()).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("PDF, JPG o PNG")));
    }

    @Test
    @DisplayName("el buscador de SKUs sirve para elegir la línea")
    void buscadorDeSkus() throws Exception {
        mockMvc.perform(get("/api/skus").param("q", "ARM-AVI").session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-NEG"))
                .andExpect(jsonPath("$[0].producto").value("Armazón Aviator"));
    }

    @Test
    @DisplayName("el consultor no crea documentos")
    void permisosDocumento() throws Exception {
        String proveedor = crearProveedor(sesion("operador"), "Óptica Mayorista SAC", "20512345678");

        mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDocumento(proveedor, "G001-100", "")))
                .andExpect(status().isForbidden());

        assertThat(documentoRepository.count()).isZero();
    }

    @Test
    @DisplayName("un documento que no existe responde 404")
    void documentoInexistente() throws Exception {
        mockMvc.perform(get("/api/documentos/" + UUID.randomUUID()).session(sesion("operador")))
                .andExpect(status().isNotFound());
    }
}
