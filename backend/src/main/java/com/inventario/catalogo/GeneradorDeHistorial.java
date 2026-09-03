package com.inventario.catalogo;

import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.common.ConflictoDeCatalogo;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;

/**
 * US-36: "el historial se puede exportar a Excel".
 *
 * <p>Sale exactamente lo que se está viendo: si la pantalla filtró por marzo,
 * el archivo trae marzo. Un export que ignora el filtro obliga a filtrar otra
 * vez en Excel y hace dudar de si es el mismo dato.
 *
 * <p>Las fechas van como fecha de verdad y los importes como número, no como
 * texto: un archivo donde no se puede sumar una columna no sirve para revisar
 * una diferencia de stock, que es justo para lo que se exporta.
 */
final class GeneradorDeHistorial {

    /** CLAUDE.md: la zona del negocio. Excel no guarda zona, así que se convierte. */
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private static final String[] COLUMNAS = {
            "fecha", "tipo", "cantidad", "saldo_resultante", "origen", "usuario",
            "motivo", "referencia", "costo_unitario", "costo_promedio", "estado", "anula_a",
    };

    private GeneradorDeHistorial() {
    }

    static byte[] generar(String sku, List<MovimientoResponse> historia) {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            // El SKU en la pestaña: quien abre tres exportaciones a la vez
            // necesita saber cuál es cuál sin mirar el nombre del archivo.
            Sheet hoja = libro.createSheet(
                    org.apache.poi.ss.util.WorkbookUtil.createSafeSheetName(sku));

            Font negrita = libro.createFont();
            negrita.setBold(true);
            CellStyle encabezado = libro.createCellStyle();
            encabezado.setFont(negrita);

            CreationHelper formatos = libro.getCreationHelper();
            CellStyle fecha = libro.createCellStyle();
            fecha.setDataFormat(formatos.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
            CellStyle dinero = libro.createCellStyle();
            dinero.setDataFormat(formatos.createDataFormat().getFormat("#,##0.00"));

            Row cabecera = hoja.createRow(0);
            for (int i = 0; i < COLUMNAS.length; i++) {
                Cell celda = cabecera.createCell(i);
                celda.setCellValue(COLUMNAS[i]);
                celda.setCellStyle(encabezado);
            }

            int fila = 1;
            for (MovimientoResponse movimiento : historia) {
                escribir(hoja.createRow(fila++), movimiento, fecha, dinero);
            }

            for (int i = 0; i < COLUMNAS.length; i++) {
                hoja.autoSizeColumn(i);
            }

            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo generar el archivo del historial.");
        }
    }

    private static void escribir(Row fila, MovimientoResponse movimiento,
                                 CellStyle estiloFecha, CellStyle estiloDinero) {
        // La hora del negocio, no la del servidor. Excel guarda un número sin
        // zona, así que si se le pasa el instante lo escribe en la zona de la
        // JVM: una venta de las 9 de la noche en Lima aparecería a las 2 de la
        // mañana del día siguiente, y quien concilia por fecha la contaría en
        // el día equivocado.
        Cell cuando = fila.createCell(0);
        cuando.setCellValue(movimiento.ocurridoEn().atZoneSameInstant(LIMA).toLocalDateTime());
        cuando.setCellStyle(estiloFecha);

        fila.createCell(1).setCellValue(movimiento.tipo());
        fila.createCell(2).setCellValue(movimiento.cantidad());
        if (movimiento.saldoResultante() != null) {
            fila.createCell(3).setCellValue(movimiento.saldoResultante());
        }
        fila.createCell(4).setCellValue(movimiento.canalOrigen());
        fila.createCell(5).setCellValue(movimiento.usuario());
        texto(fila, 6, movimiento.motivo());
        texto(fila, 7, movimiento.referencia());
        importe(fila, 8, movimiento.costoUnitario(), estiloDinero);
        importe(fila, 9, movimiento.costoPromedioResultante(), estiloDinero);

        // US-36: "las anulaciones aparecen enlazadas a su movimiento original".
        // En una hoja de cálculo el enlace es el id, que es lo que permite
        // encontrar la otra fila.
        fila.createCell(10).setCellValue(estado(movimiento));
        texto(fila, 11, movimiento.anulaA() == null ? null : movimiento.anulaA().toString());
    }

    private static String estado(MovimientoResponse movimiento) {
        if (movimiento.anulado()) {
            return "anulado";
        }
        return movimiento.anulaA() != null ? "anulación" : "vigente";
    }

    private static void texto(Row fila, int columna, String valor) {
        if (valor != null && !valor.isBlank()) {
            fila.createCell(columna).setCellValue(valor);
        }
    }

    private static void importe(Row fila, int columna, BigDecimal valor, CellStyle estilo) {
        if (valor == null) {
            return;
        }
        Cell celda = fila.createCell(columna);
        celda.setCellValue(valor.doubleValue());
        celda.setCellStyle(estilo);
    }
}
