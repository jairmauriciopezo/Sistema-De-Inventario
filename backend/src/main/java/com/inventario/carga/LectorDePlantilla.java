package com.inventario.carga;

import com.inventario.carga.dto.FilaCarga;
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
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Turns the .xlsx of US-01 into rows. It validates nothing beyond shape. */
@Component
public class LectorDePlantilla {

    /**
     * Every cell is read as text. Excel stores a UPC typed as digits as a
     * number, and left alone POI would hand back "7.50123456789E12" -- which
     * would then fail to match anything the scanner reads.
     */
    private final DataFormatter formateador = new DataFormatter();

    public List<FilaCarga> leer(InputStream entrada) {
        try (Workbook libro = new XSSFWorkbook(entrada)) {
            Sheet hoja = libro.getSheetAt(0);
            if (hoja == null || hoja.getPhysicalNumberOfRows() == 0) {
                throw new ConflictoDeCatalogo("El archivo está vacío.");
            }

            Map<ColumnaPlantilla, Integer> columnas = ubicarColumnas(hoja.getRow(hoja.getFirstRowNum()));
            List<FilaCarga> filas = new ArrayList<>();

            for (int i = hoja.getFirstRowNum() + 1; i <= hoja.getLastRowNum(); i++) {
                Row fila = hoja.getRow(i);
                if (fila == null) {
                    continue;
                }
                // Excel rows are 1-based for the person reading the error.
                FilaCarga leida = leerFila(fila, columnas, i + 1);
                if (!leida.estaVacia()) {
                    filas.add(leida);
                }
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
                    "No se pudo leer el archivo. Verifica que sea un .xlsx generado desde la plantilla.");
        }
    }

    private Map<ColumnaPlantilla, Integer> ubicarColumnas(Row encabezado) {
        if (encabezado == null) {
            throw new ConflictoDeCatalogo("El archivo no tiene fila de encabezados.");
        }

        Map<String, Integer> porNombre = new java.util.HashMap<>();
        for (int i = encabezado.getFirstCellNum(); i < encabezado.getLastCellNum(); i++) {
            String texto = texto(encabezado.getCell(i));
            if (texto != null) {
                porNombre.put(normalizar(texto), i);
            }
        }

        Map<ColumnaPlantilla, Integer> columnas = new EnumMap<>(ColumnaPlantilla.class);
        List<String> faltantes = new ArrayList<>();
        for (ColumnaPlantilla columna : ColumnaPlantilla.todas()) {
            Integer indice = porNombre.get(columna.encabezado());
            if (indice == null) {
                // Optional columns may simply be absent from the sheet.
                if (columna.esObligatoria()) {
                    faltantes.add(columna.encabezado());
                }
                continue;
            }
            columnas.put(columna, indice);
        }

        if (!faltantes.isEmpty()) {
            throw new ConflictoDeCatalogo(
                    "Al archivo le faltan columnas obligatorias: " + String.join(", ", faltantes)
                            + ". Descarga la plantilla y vuelve a intentar.");
        }
        return columnas;
    }

    private FilaCarga leerFila(Row fila, Map<ColumnaPlantilla, Integer> columnas, int numeroFila) {
        Map<String, String> precios = new LinkedHashMap<>();
        for (ColumnaPlantilla columna : ColumnaPlantilla.precios()) {
            String valor = valor(fila, columnas, columna);
            if (valor != null) {
                precios.put(columna.canal(), valor);
            }
        }

        return new FilaCarga(
                numeroFila,
                valor(fila, columnas, ColumnaPlantilla.PRODUCTO_CODIGO),
                valor(fila, columnas, ColumnaPlantilla.NOMBRE),
                valor(fila, columnas, ColumnaPlantilla.MARCA),
                valor(fila, columnas, ColumnaPlantilla.SKU),
                valor(fila, columnas, ColumnaPlantilla.UPC),
                valor(fila, columnas, ColumnaPlantilla.VARIANTE_NOMBRE),
                valor(fila, columnas, ColumnaPlantilla.VARIANTE_VALOR),
                valor(fila, columnas, ColumnaPlantilla.FOTO_ARCHIVO),
                precios);
    }

    private String valor(Row fila, Map<ColumnaPlantilla, Integer> columnas, ColumnaPlantilla columna) {
        Integer indice = columnas.get(columna);
        return indice == null ? null : texto(fila.getCell(indice));
    }

    private String texto(Cell celda) {
        if (celda == null) {
            return null;
        }
        String valor = formateador.formatCellValue(celda).trim();
        return valor.isEmpty() ? null : valor;
    }

    /** Headers survive a stray capital or accidental spaces around them. */
    private String normalizar(String texto) {
        return texto.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
