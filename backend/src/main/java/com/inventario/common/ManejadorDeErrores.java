package com.inventario.common;

import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

/**
 * Turns the exceptions the catalogue raises into a shape the frontend can show
 * verbatim. Every message is written for the person reading it, not for a log.
 */
@RestControllerAdvice
public class ManejadorDeErrores {

    public record ErrorResponse(String mensaje, List<ErrorDeCampo> campos) {

        public static ErrorResponse de(String mensaje) {
            return new ErrorResponse(mensaje, List.of());
        }
    }

    public record ErrorDeCampo(String campo, String mensaje) {
    }

    @ExceptionHandler(NoEncontrado.class)
    public ResponseEntity<ErrorResponse> noEncontrado(NoEncontrado ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ErrorResponse.de(ex.getMessage()));
    }

    @ExceptionHandler(ConflictoDeCatalogo.class)
    public ResponseEntity<ErrorResponse> conflicto(ConflictoDeCatalogo ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse.de(ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> validacion(MethodArgumentNotValidException ex) {
        List<ErrorDeCampo> campos = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ErrorDeCampo(error.getField(), error.getDefaultMessage()))
                .toList();

        return ResponseEntity.badRequest()
                .body(new ErrorResponse("Revisa los datos del formulario.", campos));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> violacionDeRestriccion(ConstraintViolationException ex) {
        return ResponseEntity.badRequest().body(ErrorResponse.de("Revisa los datos del formulario."));
    }

    /**
     * Last line of defence. The service checks uniqueness before saving, but two
     * concurrent requests can both pass that check and only the unique index
     * separates them -- the same reasoning as the idempotency key of rule 3.
     * Which constraint tripped is not spelled out here: the message would leak
     * schema names to the browser.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> integridad(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse.de(
                "Otro registro del catálogo ya usa alguno de esos valores. Recarga y vuelve a intentar."));
    }
}
