package com.inventario.carga;

import com.inventario.carga.dto.ResultadoCarga;
import com.inventario.carga.dto.VistaPreviaCarga;
import com.inventario.common.ConflictoDeCatalogo;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * US-01. Importing the catalogue belongs to the operador, same as any other
 * write to it.
 */
@RestController
@RequestMapping("/api/catalogo/carga")
public class CargaController {

    private final CargaMasivaService cargaMasivaService;

    public CargaController(CargaMasivaService cargaMasivaService) {
        this.cargaMasivaService = cargaMasivaService;
    }

    /** The official template of US-01, as a file rather than a description. */
    @GetMapping("/plantilla")
    public ResponseEntity<Resource> plantilla() {
        ByteArrayResource archivo = new ByteArrayResource(cargaMasivaService.plantilla());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"plantilla-catalogo.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(archivo);
    }

    /** US-01: totals and problems before anything is saved. */
    @PostMapping("/vista-previa")
    @PreAuthorize("hasRole('OPERADOR')")
    public VistaPreviaCarga vistaPrevia(@RequestParam("archivo") MultipartFile archivo,
                                        @RequestParam(name = "imagenes", required = false) MultipartFile imagenes) {
        try (InputStream datos = abrir(archivo); InputStream zip = abrirOpcional(imagenes)) {
            return cargaMasivaService.vistaPrevia(datos, zip);
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo leer el archivo.");
        }
    }

    /** US-01: all or nothing. */
    @PostMapping
    @PreAuthorize("hasRole('OPERADOR')")
    public ResultadoCarga importar(@RequestParam("archivo") MultipartFile archivo,
                                   @RequestParam(name = "imagenes", required = false) MultipartFile imagenes) {
        try (InputStream datos = abrir(archivo); InputStream zip = abrirOpcional(imagenes)) {
            return cargaMasivaService.importar(datos, zip);
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo leer el archivo.");
        }
    }

    private InputStream abrir(MultipartFile archivo) throws IOException {
        if (archivo == null || archivo.isEmpty()) {
            throw new ConflictoDeCatalogo("Adjunta el archivo .xlsx del catalogo.");
        }
        return archivo.getInputStream();
    }

    private InputStream abrirOpcional(MultipartFile archivo) throws IOException {
        return archivo == null || archivo.isEmpty() ? null : archivo.getInputStream();
    }
}
