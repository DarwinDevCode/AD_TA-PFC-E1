package ec.edu.uteq.sgac.postulaciones;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
class ErroresApi {
    static ProblemDetail problema(HttpServletRequest request, HttpStatus estado, String detalle) {
        var problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setInstance(URI.create(request.getRequestURI()));
        return problema;
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail regla(ResponseStatusException ex, HttpServletRequest request) {
        var status = HttpStatus.valueOf(ex.getStatusCode().value());
        return problema(request, status, ex.getReason() == null ? status.getReasonPhrase() : ex.getReason());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacion(MethodArgumentNotValidException ex, HttpServletRequest request) {
        var problema = problema(request, HttpStatus.BAD_REQUEST, "Revisa los campos de la solicitud.");
        problema.setProperty("errores", ex.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("campo", error.getField(), "mensaje", error.getDefaultMessage()))
                .toList());
        return problema;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class})
    ProblemDetail entrada(Exception ex, HttpServletRequest request) {
        var problema = problema(request, HttpStatus.BAD_REQUEST, "El cuerpo o los parámetros no son válidos.");
        String campo = ex instanceof MethodArgumentTypeMismatchException parametro ? parametro.getName() : "solicitud";
        problema.setProperty("errores", List.of(Map.of("campo", campo, "mensaje", "Comprueba el formato y el rango.")));
        return problema;
    }
}
