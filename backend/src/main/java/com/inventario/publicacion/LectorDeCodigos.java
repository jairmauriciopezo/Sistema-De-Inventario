package com.inventario.publicacion;

import com.inventario.common.ConflictoDeCatalogo;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * US-23: lee el catálogo exportado por una plataforma para cruzarlo por UPC.
 *
 * <p>Se piden dos columnas con nombre, {@code codigo_externo} y {@code upc}, en
 * lugar de adivinarlas entre las veinte que trae cualquier exportación. Adivinar
 * fallaría distinto en cada plataforma y el operador no sabría por qué.
 */
@Component
public class LectorDeCodigos {

    static final String COLUMNA_CODIGO = "codigo_externo";
    static final String COLUMNA_UPC = "upc";

    /**
     * Cada celda se lee como texto. Un UPC tecleado como número lo guarda Excel
     * como número, y POI devolvería "7.50123456789E12", que no cruzaría con
     * nada.
     */
    private final DataFormatter formateador = new DataFormatter();

    /** Una fila del archivo, tal como vino. */
    public record FilaDeCodigo(int fila, String codigoExterno, String upc) {
    }

    public List<FilaDeCodigo> leer(InputStream entrada) {
        try (Workbook libro = new XSSFWorkbook(entrada)) {
            Sheet hoja = libro.getSheetAt(0);
            if (hoja == null || hoja.getPhysicalNumberOfRows() == 0) {
                throw new ConflictoDeCatalogo("El archivo está vacío.");
            }

            Map<String, Integer> columnas = ubicarColumnas(hoja.getRow(hoja.getFirstRowNum()));
            List<FilaDeCodigo> filas = new ArrayList<>();

            for (int i = hoja.getFirstRowNum() + 1; i <= hoja.getLastRowNum(); i++) {
                Row fila = hoja.getRow(i);
                if (fila == null) {
                    continue;
                }
                String codigo = texto(fila.getCell(columnas.get(COLUMNA_CODIGO)));
                String upc = texto(fila.getCell(columnas.get(COLUMNA_UPC)));
                if (codigo == null && upc == null) {
                    continue;
                }
                // Las filas de Excel son 1-based para quien lee el error.
                filas.add(new FilaDeCodigo(i + 1, codigo, upc));
            }

            if (filas.isEmpty()) {
                throw new ConflictoDeCatalogo("El archivo no tiene ninguna fila de datos.");
            }
            return filas;
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ConflictoDeCatalogo conflicto) {
                throw conflicto;
            }
            throw new ConflictoDeCatalogo(
                    "No se pudo leer el archivo. Tiene que ser un .xlsx con las columnas '"
                            + COLUMNA_CODIGO + "' y '" + COLUMNA_UPC + "'.");
        }
    }

    private Map<String, Integer> ubicarColumnas(Row encabezado) {
        if (encabezado == null) {
            throw new ConflictoDeCatalogo("El archivo no tiene fila de encabezados.");
        }

        Map<String, Integer> porNombre = new HashMap<>();
        for (int i = encabezado.getFirstCellNum(); i < encabezado.getLastCellNum(); i++) {
            String texto = texto(encabezado.getCell(i));
            if (texto != null) {
                porNombre.put(normalizar(texto), i);
            }
        }

        List<String> faltantes = new ArrayList<>();
        for (String columna : List.of(COLUMNA_CODIGO, COLUMNA_UPC)) {
            if (!porNombre.containsKey(columna)) {
                faltantes.add(columna);
            }
        }
        if (!faltantes.isEmpty()) {
            throw new ConflictoDeCatalogo("Al archivo le faltan columnas: "
                    + String.join(", ", faltantes)
                    + ". Deja solo el código de la plataforma y el código de barras, con esos nombres.");
        }
        return porNombre;
    }

    private String texto(Cell celda) {
        if (celda == null) {
            return null;
        }
        String valor = formateador.formatCellValue(celda).trim();
        return valor.isEmpty() ? null : valor;
    }

    private String normalizar(String texto) {
        return texto.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
