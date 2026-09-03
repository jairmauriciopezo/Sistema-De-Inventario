package com.inventario.catalogo;

import com.inventario.LimpiezaDeDatos;
import com.inventario.movimiento.CanalOrigen;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.movimiento.TipoMovimiento;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.Usuario;
import com.inventario.usuario.UsuarioRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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

import java.io.ByteArrayInputStream;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-36: rastrear una diferencia de stock y entender qué pasó. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class HistorialAuditableTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Usuario operador;
    private Sku negro;

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        operador = SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        negro = new Sku();
        negro.setSku("ARM-AVI-NEG");
        negro.setUpc("7501234567890");
        producto.agregarSku(negro);
        productoRepository.save(producto);
    }

    // --- ayudas -------------------------------------------------------------

    /** Una fecha del negocio: las 10 de la mañana en Lima de ese día. */
    private static OffsetDateTime dia(int mes, int dia) {
        return OffsetDateTime.of(2026, mes, dia, 10, 0, 0, 0,
                LIMA.getRules().getOffset(java.time.LocalDateTime.of(2026, mes, dia, 10, 0)));
    }

    private Movimiento movimiento(TipoMovimiento tipo, int cantidad, CanalOrigen canal,
                                  OffsetDateTime cuando) {
        return movimientoRepository.save(Movimiento.builder()
                .sku(negro).tipo(tipo).cantidad(cantidad)
                .canalOrigen(canal).usuario(operador).ocurridoEn(cuando)
                .build());
    }

    /** El estante: entra 10, salen 3, entran 5, salen 2. Saldos 10, 7, 12, 10. */
    private void movimientosDeEjemplo() {
        movimiento(TipoMovimiento.INVENTARIO_INICIAL, 10, CanalOrigen.INTERNO, dia(3, 1));
        movimiento(TipoMovimiento.SALIDA_VENTA_PRESENCIAL, -3, CanalOrigen.PRESENCIAL, dia(3, 10));
        movimiento(TipoMovimiento.ENTRADA_COMPRA, 5, CanalOrigen.INTERNO, dia(3, 20));
        movimiento(TipoMovimiento.SALIDA_VENTA_PRESENCIAL, -2, CanalOrigen.WEB, dia(4, 5));
    }

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private String url(String consulta) {
        return "/api/skus/" + negro.getId() + "/movimientos" + consulta;
    }

    // --- criterios de aceptación --------------------------------------------

    @Test
    @DisplayName("cada movimiento dice con qué saldo dejó el estante")
    void elSaldoAcompanaCadaMovimiento() throws Exception {
        movimientosDeEjemplo();

        mockMvc.perform(get(url("")).session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].saldoResultante").value(10))
                .andExpect(jsonPath("$[1].saldoResultante").value(7))
                .andExpect(jsonPath("$[2].saldoResultante").value(12))
                .andExpect(jsonPath("$[3].saldoResultante").value(10))
                // Y lo demás que pide el criterio: fecha, tipo, cantidad,
                // usuario y referencia.
                .andExpect(jsonPath("$[1].tipo").value("SALIDA_VENTA_PRESENCIAL"))
                .andExpect(jsonPath("$[1].cantidad").value(-3))
                .andExpect(jsonPath("$[1].usuario").value(operador.getNombre()))
                .andExpect(jsonPath("$[1].ocurridoEn").exists());
    }

    @Test
    @DisplayName("filtrar por tipo no reescribe el saldo: sigue siendo el real")
    void filtrarNoCambiaElSaldo() throws Exception {
        movimientosDeEjemplo();

        // Solo las ventas. Si el saldo se recalculara sobre lo que sobrevive al
        // filtro daría -3 y -5, un estante que nunca existió.
        mockMvc.perform(get(url("?tipo=SALIDA_VENTA_PRESENCIAL")).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].saldoResultante").value(7))
                .andExpect(jsonPath("$[1].saldoResultante").value(10));
    }

    @Test
    @DisplayName("el rango de fechas incluye los dos extremos, en la hora del negocio")
    void filtraPorRangoDeFechas() throws Exception {
        movimientosDeEjemplo();
        // Las 9 de la noche del 20 en Lima ya es el 21 en UTC. Pertenece al 20.
        movimiento(TipoMovimiento.SALIDA_MERMA, -1, CanalOrigen.INTERNO,
                OffsetDateTime.of(2026, 3, 20, 21, 0, 0, 0,
                        LIMA.getRules().getOffset(java.time.LocalDateTime.of(2026, 3, 20, 21, 0))));

        mockMvc.perform(get(url("?desde=2026-03-10&hasta=2026-03-20")).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].tipo").value("SALIDA_VENTA_PRESENCIAL"))
                .andExpect(jsonPath("$[2].tipo").value("SALIDA_MERMA"));
    }

    @Test
    @DisplayName("filtra por canal de origen")
    void filtraPorCanal() throws Exception {
        movimientosDeEjemplo();

        mockMvc.perform(get(url("?canal=WEB")).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].canalOrigen").value("WEB"))
                // Su saldo sigue siendo el del estante completo.
                .andExpect(jsonPath("$[0].saldoResultante").value(10));
    }

    @Test
    @DisplayName("la anulación queda enlazada a su movimiento original")
    void laAnulacionQuedaEnlazada() throws Exception {
        movimiento(TipoMovimiento.INVENTARIO_INICIAL, 10, CanalOrigen.INTERNO, dia(3, 1));
        MockHttpSession operadorSesion = sesion("operador");
        String idOriginal = movimientoRepository.findAll().getFirst().getId().toString();

        mockMvc.perform(post("/api/movimientos/" + idOriginal + "/anular")
                        .with(csrf()).session(operadorSesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Conté el estante equivocado\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get(url("")).session(operadorSesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].anulado").value(true))
                .andExpect(jsonPath("$[0].anulaA").doesNotExist())
                .andExpect(jsonPath("$[1].anulaA").value(idOriginal))
                // El par se anula: el estante vuelve a cero.
                .andExpect(jsonPath("$[1].saldoResultante").value(0));
    }

    @Test
    @DisplayName("el Excel trae lo mismo que la pantalla, con el mismo filtro")
    void elExcelTraeLoMismoQueLaPantalla() throws Exception {
        movimientosDeEjemplo();

        MvcResult descarga = mockMvc.perform(
                        get(url(".xlsx?tipo=SALIDA_VENTA_PRESENCIAL")).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("historial-ARM-AVI-NEG.xlsx")))
                .andReturn();

        List<List<String>> filas = leer(descarga.getResponse().getContentAsByteArray());
        assertThat(filas.getFirst()).contains("fecha", "tipo", "cantidad", "saldo_resultante",
                "origen", "usuario", "referencia", "estado", "anula_a");
        // Dos ventas, con el saldo real y no el del subconjunto.
        assertThat(filas).hasSize(3);
        assertThat(filas.get(1)).contains("SALIDA_VENTA_PRESENCIAL", "-3", "7");
        assertThat(filas.get(2)).contains("SALIDA_VENTA_PRESENCIAL", "-2", "10");
    }

    @Test
    @DisplayName("la fecha del archivo es la hora del negocio, no la del servidor")
    void elExcelUsaLaHoraDeLima() throws Exception {
        // Las 9 de la noche del 15 en Lima son las 2 de la mañana del 16 en UTC.
        movimiento(TipoMovimiento.INVENTARIO_INICIAL, 4, CanalOrigen.INTERNO,
                OffsetDateTime.of(2026, 3, 15, 21, 0, 0, 0,
                        LIMA.getRules().getOffset(java.time.LocalDateTime.of(2026, 3, 15, 21, 0))));

        MvcResult descarga = mockMvc.perform(get(url(".xlsx")).session(sesion("operador")))
                .andExpect(status().isOk()).andReturn();

        try (Workbook libro = new XSSFWorkbook(
                new ByteArrayInputStream(descarga.getResponse().getContentAsByteArray()))) {
            var celda = libro.getSheetAt(0).getRow(1).getCell(0);
            // Si se escribiera el instante crudo, acá diría 16 a las 02:00 y
            // quien concilie por fecha contaría la venta en el día equivocado.
            assertThat(celda.getLocalDateTimeCellValue())
                    .isEqualTo(java.time.LocalDateTime.of(2026, 3, 15, 21, 0));
        }
    }

    @Test
    @DisplayName("un consultor también exporta: rastrear no es escribir")
    void elConsultorTambienExporta() throws Exception {
        movimientosDeEjemplo();

        mockMvc.perform(get(url(".xlsx")).session(sesion("consultor")))
                .andExpect(status().isOk());
    }

    /** Lee el .xlsx a texto plano para poder afirmar sobre él. */
    private static List<List<String>> leer(byte[] archivo) throws Exception {
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            Sheet hoja = libro.getSheetAt(0);
            List<List<String>> filas = new ArrayList<>();
            for (Row fila : hoja) {
                List<String> celdas = new ArrayList<>();
                for (int i = 0; i < 12; i++) {
                    var celda = fila.getCell(i);
                    if (celda == null) {
                        celdas.add("");
                    } else if (celda.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                        double valor = celda.getNumericCellValue();
                        celdas.add(valor == Math.rint(valor)
                                ? String.valueOf((long) valor)
                                : String.valueOf(valor));
                    } else {
                        celdas.add(celda.getStringCellValue());
                    }
                }
                filas.add(celdas);
            }
            return filas;
        }
    }
}
