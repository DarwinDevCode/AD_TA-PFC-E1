package ec.edu.uteq.bccp.evaluaciones;

import com.fasterxml.jackson.databind.JsonMappingException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
class ErroresApi {
    private static final Logger log = LoggerFactory.getLogger(ErroresApi.class);

    @ExceptionHandler(FalloApi.class)
    ResponseEntity<RespuestaError> fallo(FalloApi fallo) {
        return ResponseEntity.status(fallo.estado).body(fallo.cuerpo);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<RespuestaError> cuerpoInvalido(MethodArgumentNotValidException ex) {
        return fallo(FalloApi.solicitudInvalida(ex.getFieldErrors().stream()
                .map(error -> new RespuestaError.Detalle(error.getField(), error.getDefaultMessage()))
                .toList()));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<RespuestaError> parametroInvalido(HandlerMethodValidationException ex) {
        return fallo(FalloApi.solicitudInvalida(ex.getParameterValidationResults().stream()
                .flatMap(resultado -> resultado.getResolvableErrors().stream()
                        .map(error -> new RespuestaError.Detalle(
                                resultado.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<RespuestaError> formatoInvalido(MethodArgumentTypeMismatchException ex) {
        return fallo(FalloApi.solicitudInvalida(List.of(
                new RespuestaError.Detalle(ex.getName(), "Tiene un formato no válido."))));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<RespuestaError> cuerpoIlegible(HttpMessageNotReadableException ex) {
        var campo = ex.getCause() instanceof JsonMappingException mapeo && !mapeo.getPath().isEmpty()
                ? mapeo.getPath().getLast().getFieldName()
                : "cuerpo";
        return fallo(FalloApi.solicitudInvalida(List.of(
                new RespuestaError.Detalle(campo, "No es un JSON válido o tiene un tipo incorrecto."))));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<RespuestaError> otro(Exception ex) {
        if (ex instanceof ErrorResponse respuesta && respuesta.getStatusCode().is4xxClientError()) {
            var fallo = respuesta.getStatusCode().value() == HttpStatus.NOT_FOUND.value()
                    ? FalloApi.noEncontrado()
                    : FalloApi.solicitudInvalida(null);
            return ResponseEntity.status(respuesta.getStatusCode()).body(fallo.cuerpo);
        }
        log.error("No se completó la operación", ex);
        return fallo(FalloApi.errorInterno());
    }
}
