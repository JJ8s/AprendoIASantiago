package cl.triskeledu.progreso.controller;

import cl.triskeledu.progreso.dto.Dtos.ErrorResponse;
import cl.triskeledu.progreso.service.Excepciones.NoEncontrado;
import cl.triskeledu.progreso.service.Excepciones.ServicioNoDisponible;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(NoEncontrado.class)
    public ResponseEntity<ErrorResponse> noEncontrado(NoEncontrado e) {
        return respuesta(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /** 503: la app lo trata como "sin conexión" (guarda en el teléfono y avisa). */
    @ExceptionHandler(ServicioNoDisponible.class)
    public ResponseEntity<ErrorResponse> servicioNoDisponible(ServicioNoDisponible e) {
        return respuesta(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    private ResponseEntity<ErrorResponse> respuesta(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(new ErrorResponse(estado.value(), mensaje));
    }
}
