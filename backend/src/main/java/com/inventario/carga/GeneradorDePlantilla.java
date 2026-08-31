package com.inventario.carga;

import com.inventario.common.ConflictoDeCatalogo;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Emits the official template of US-01.
 *
 * <p>The backlog names the template without defining it. Generating it here
 * makes it a real file the business can fill in, instead of a set of column
 * names someone has to be told about.
 */
final class GeneradorDePlantilla {

    private GeneradorDePlantilla() {
    }

    static byte[] generar() {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("productos");

            Font negrita = libro.createFont();
            negrita.setBold(true);
            CellStyle estiloEncabezado = libro.createCellStyle();
            estiloEncabezado.setFont(negrita);

            encabezados(hoja, estiloEncabezado);

            // The examples live on a second sheet, and the importer only reads
            // the first. Putting them on the sheet to be filled in would import
            // them as real products the day someone types their rows underneath
            // and forgets to delete them.
            Sheet ejemplos = libro.createSheet("ejemplo");
            encabezados(ejemplos, estiloEncabezado);
            ejemplo(ejemplos, 1, "P001", "Armazon Aviator", "RayBan", "ARM-AVI", "7501234567890",
                    null, null, "P001.jpg", "189.90", "199.90", "195.00");
            ejemplo(ejemplos, 2, "P002", "Armazon Wayfarer", "RayBan", "WAY-NEG", "7509999999999",
                    "color", "negro", "P002.jpg", "159.90", "169.90", null);
            ejemplo(ejemplos, 3, "P002", "Armazon Wayfarer", "RayBan", "WAY-AZU", "7509999999999",
                    "color", "azul", "P002.jpg", "159.90", "169.90", null);

            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo generar la plantilla.");
        }
    }

    private static void encabezados(Sheet hoja, CellStyle estilo) {
        Row encabezado = hoja.createRow(0);
        int i = 0;
        for (ColumnaPlantilla columna : ColumnaPlantilla.todas()) {
            Cell celda = encabezado.createCell(i);
            celda.setCellValue(columna.encabezado());
            celda.setCellStyle(estilo);
            hoja.setColumnWidth(i, 18 * 256);
            i++;
        }
    }

    private static void ejemplo(Sheet hoja, int fila, String... valores) {
        Row row = hoja.createRow(fila);
        for (int i = 0; i < valores.length; i++) {
            if (valores[i] != null) {
                row.createCell(i).setCellValue(valores[i]);
            }
        }
    }
}
