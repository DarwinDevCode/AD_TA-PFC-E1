package ec.edu.uteq.sgac.postulaciones;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

interface Postulaciones extends JpaRepository<Postulacion, UUID> {}

@Service
class RegistroPostulaciones {
    private final Convocatorias convocatorias;
    private final Postulaciones postulaciones;
    private final JdbcClient jdbc;
    private final Outbox outbox;

    RegistroPostulaciones(Convocatorias convocatorias, Postulaciones postulaciones, JdbcClient jdbc, Outbox outbox) {
        this.convocatorias = convocatorias;
        this.postulaciones = postulaciones;
        this.jdbc = jdbc;
        this.outbox = outbox;
    }

    @Transactional
    Postulacion registrar(PostulacionesApi.NuevaPostulacion datos, String estudiante) {
        var convocatoria = convocatorias.findById(datos.convocatoriaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Convocatoria inexistente."));
        var momento = Instant.now();
        if (!convocatoria.admitePostulaciones(momento)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "La convocatoria está fuera de plazo.");
        }
        var nueva = new Postulacion(datos, estudiante, momento);
        try {
            postulaciones.saveAndFlush(nueva);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof ConstraintViolationException causa
                    && "postulacion_convocatoria_estudiante".equals(causa.getConstraintName())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La postulación ya existe.", ex);
            }
            throw ex;
        }
        jdbc.sql("""
                INSERT INTO historial_estado (id, postulacion_id, actor_id, estado_nuevo, fecha_hora)
                VALUES (:id, :postulacion, :actor, :estado, :fecha)
                """).param("id", UUID.randomUUID()).param("postulacion", nueva.id)
                .param("actor", estudiante).param("estado", nueva.estado)
                .param("fecha", java.sql.Timestamp.from(momento)).update();
        outbox.registrarAlta(nueva);
        return nueva;
    }

    Postulacion consultar(UUID id, JwtAuthenticationToken identidad) {
        var postulacion = postulaciones.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Postulación inexistente."));
        var coordinador = identidad.getAuthorities().stream()
                .anyMatch(autoridad -> autoridad.getAuthority().equals("ROLE_coordinador"));
        if (!coordinador && !postulacion.estudianteId.equals(identidad.getToken().getSubject())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes consultar esta postulación.");
        }
        return postulacion;
    }
}

@RestController
@RequestMapping("/api/v1/postulaciones")
class PostulacionesApi {
    private final RegistroPostulaciones registro;

    PostulacionesApi(RegistroPostulaciones registro) {
        this.registro = registro;
    }

    @PostMapping
    ResponseEntity<Vista> crear(@RequestBody @Valid NuevaPostulacion datos, JwtAuthenticationToken identidad) {
        var nueva = registro.registrar(datos, identidad.getToken().getSubject());
        return ResponseEntity.created(URI.create("/api/v1/postulaciones/" + nueva.id)).body(Vista.desde(nueva));
    }

    @GetMapping("/{postulacionId}")
    Vista consultar(@PathVariable UUID postulacionId, JwtAuthenticationToken identidad) {
        return Vista.desde(registro.consultar(postulacionId, identidad));
    }

    record Documento(@NotBlank String nombre, @NotBlank String referencia) {}
    record NuevaPostulacion(@NotNull UUID convocatoriaId, @NotEmpty List<@NotNull @Valid Documento> documentos) {}
    record Vista(UUID id, UUID convocatoriaId, List<Documento> documentos, String estudianteId,
                 String estado, String validacion, Instant fechaRegistro) {
        static Vista desde(Postulacion postulacion) {
            return new Vista(postulacion.id, postulacion.convocatoriaId, postulacion.documentos,
                    postulacion.estudianteId, postulacion.estado, postulacion.validacion, postulacion.fechaRegistro);
        }
    }
}
