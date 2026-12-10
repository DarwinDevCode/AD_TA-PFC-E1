package ec.edu.uteq.bccp.evaluaciones;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/evaluaciones")
class EvaluacionesApi {
    private static final String RANGO_CALIFICACION = "Debe estar entre 0 y 10.";
    private static final String LIMITE_OBSERVACIONES = "Admite hasta 1000 caracteres.";

    private final RegistroEvaluaciones registro;

    EvaluacionesApi(RegistroEvaluaciones registro) {
        this.registro = registro;
    }

    @GetMapping
    PaginaEvaluaciones listar(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "Debe ser mayor o igual a 1.") int pagina,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "Debe estar entre 1 y 100.")
            @Max(value = 100, message = "Debe estar entre 1 y 100.") int tamano,
            @RequestParam(required = false) UUID solicitudId,
            @AuthenticationPrincipal Jwt jwt) {
        return registro.listar(usuario(jwt), pagina, tamano, solicitudId);
    }

    @PostMapping
    ResponseEntity<Evaluacion> registrar(@RequestBody @Valid EvaluacionCreate datos, @AuthenticationPrincipal Jwt jwt) {
        var creada = registro.registrar(datos, usuario(jwt));
        return ResponseEntity.created(URI.create("/api/v1/evaluaciones/" + creada.id())).body(creada);
    }

    @GetMapping("/{evaluacionId}")
    Evaluacion consultar(@PathVariable UUID evaluacionId, @AuthenticationPrincipal Jwt jwt) {
        return registro.consultar(evaluacionId, usuario(jwt));
    }

    @PatchMapping("/{evaluacionId}")
    Evaluacion corregir(@PathVariable UUID evaluacionId, @RequestBody @Valid EvaluacionUpdate cambios,
                        @AuthenticationPrincipal Jwt jwt) {
        if (cambios.calificacion() == null && cambios.observaciones() == null) {
            throw FalloApi.solicitudInvalida(List.of(
                    new RespuestaError.Detalle("cuerpo", "Incluye calificacion u observaciones.")));
        }
        return registro.corregir(evaluacionId, cambios, usuario(jwt));
    }

    private static UUID usuario(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    record EvaluacionCreate(
            @NotNull(message = "Es obligatorio.") UUID solicitudId,
            @NotNull(message = "Es obligatoria.") @DecimalMin(value = "0", message = RANGO_CALIFICACION)
            @DecimalMax(value = "10", message = RANGO_CALIFICACION) Double calificacion,
            @Size(max = 1000, message = LIMITE_OBSERVACIONES) String observaciones) {}

    record EvaluacionUpdate(
            @DecimalMin(value = "0", message = RANGO_CALIFICACION)
            @DecimalMax(value = "10", message = RANGO_CALIFICACION) Double calificacion,
            @Size(max = 1000, message = LIMITE_OBSERVACIONES) String observaciones) {}

    record PaginaEvaluaciones(int pagina, int tamano, long total, List<Evaluacion> elementos) {}
}
