package ec.edu.uteq.sgac.postulaciones;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

interface Convocatorias extends JpaRepository<Convocatoria, UUID> {}

@RestController
@RequestMapping("/api/v1/convocatorias")
class ConvocatoriasApi {
    private final Convocatorias convocatorias;

    ConvocatoriasApi(Convocatorias convocatorias) {
        this.convocatorias = convocatorias;
    }

    @GetMapping
    Pagina listar(@RequestParam(defaultValue = "0") @Min(0) int page,
                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var resultado = convocatorias.findAll(PageRequest.of(page, size, Sort.by("fechaInicio", "id")));
        return new Pagina(resultado.map(Vista::desde).getContent(), page, size,
                resultado.getTotalElements(), resultado.getTotalPages());
    }

    @PostMapping
    ResponseEntity<Vista> crear(@RequestBody @Valid NuevaConvocatoria datos) {
        var guardada = convocatorias.save(new Convocatoria(datos));
        return ResponseEntity.created(URI.create("/api/v1/convocatorias/" + guardada.id))
                .body(Vista.desde(guardada));
    }

    record NuevaConvocatoria(@NotBlank String asignatura, @NotNull List<@NotBlank String> requisitos,
                             @NotNull @Positive Integer cupos, @NotNull Instant fechaInicio,
                             @NotNull Instant fechaFin) {
        @AssertTrue(message = "La fecha de fin debe ser posterior a la de inicio.")
        boolean isPeriodoValido() {
            return fechaInicio == null || fechaFin == null || fechaFin.isAfter(fechaInicio);
        }
    }

    record Vista(UUID id, String asignatura, List<String> requisitos, int cupos,
                 Instant fechaInicio, Instant fechaFin) {
        static Vista desde(Convocatoria convocatoria) {
            return new Vista(convocatoria.id, convocatoria.asignatura, convocatoria.requisitos,
                    convocatoria.cupos, convocatoria.fechaInicio, convocatoria.fechaFin);
        }
    }

    record Pagina(List<Vista> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {}
}
