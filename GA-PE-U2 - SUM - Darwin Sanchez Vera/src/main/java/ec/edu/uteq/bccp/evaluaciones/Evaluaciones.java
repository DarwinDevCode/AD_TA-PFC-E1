package ec.edu.uteq.bccp.evaluaciones;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class Evaluaciones {
    private static final String VISIBLES = """
            solicitud_id IN (SELECT solicitud_id FROM tribunal_asignado WHERE docente_id = :usuario)
            AND (CAST(:solicitud AS uuid) IS NULL OR solicitud_id = :solicitud)
            """;

    private final JdbcClient jdbc;

    Evaluaciones(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean integraTribunal(UUID solicitud, UUID docente) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM tribunal_asignado
                                       WHERE solicitud_id = :solicitud AND docente_id = :docente)
                        """)
                .param("solicitud", solicitud)
                .param("docente", docente)
                .query(Boolean.class)
                .single();
    }

    List<Evaluacion> listar(UUID usuario, UUID solicitud, int tamano, long desplazamiento) {
        return jdbc.sql("SELECT * FROM evaluacion WHERE " + VISIBLES
                        + " ORDER BY actualizado_en DESC, id LIMIT :tamano OFFSET :desplazamiento")
                .param("usuario", usuario)
                .param("solicitud", solicitud)
                .param("tamano", tamano)
                .param("desplazamiento", desplazamiento)
                .query(Evaluacion.class)
                .list();
    }

    long contar(UUID usuario, UUID solicitud) {
        return jdbc.sql("SELECT count(*) FROM evaluacion WHERE " + VISIBLES)
                .param("usuario", usuario)
                .param("solicitud", solicitud)
                .query(Long.class)
                .single();
    }

    Optional<Evaluacion> buscar(UUID id, UUID usuario, boolean bloquear) {
        return jdbc.sql("SELECT * FROM evaluacion WHERE id = :id AND " + VISIBLES + (bloquear ? " FOR UPDATE" : ""))
                .param("id", id)
                .param("usuario", usuario)
                .param("solicitud", null)
                .query(Evaluacion.class)
                .optional();
    }

    Evaluacion insertar(UUID solicitud, UUID docente, double calificacion, String observaciones) {
        return jdbc.sql("""
                        INSERT INTO evaluacion (id, solicitud_id, docente_id, calificacion, observaciones, actualizado_en)
                        VALUES (:id, :solicitud, :docente, :calificacion, :observaciones, now())
                        RETURNING *
                        """)
                .param("id", UUID.randomUUID())
                .param("solicitud", solicitud)
                .param("docente", docente)
                .param("calificacion", calificacion)
                .param("observaciones", observaciones)
                .query(Evaluacion.class)
                .single();
    }

    Evaluacion actualizar(UUID id, double calificacion, String observaciones) {
        return jdbc.sql("""
                        UPDATE evaluacion
                        SET calificacion = :calificacion, observaciones = :observaciones, actualizado_en = now()
                        WHERE id = :id
                        RETURNING *
                        """)
                .param("id", id)
                .param("calificacion", calificacion)
                .param("observaciones", observaciones)
                .query(Evaluacion.class)
                .single();
    }

    void registrarCambio(Evaluacion anterior, Evaluacion nueva, UUID usuario) {
        jdbc.sql("""
                        INSERT INTO bitacora_evaluacion (evaluacion_id, usuario_id, calificacion_anterior,
                            calificacion_nueva, observaciones_anteriores, observaciones_nuevas, registrado_en)
                        VALUES (:evaluacion, :usuario, :calificacionAnterior, :calificacionNueva,
                            :observacionesAnteriores, :observacionesNuevas, :registradoEn)
                        """)
                .param("evaluacion", nueva.id())
                .param("usuario", usuario)
                .param("calificacionAnterior", anterior.calificacion())
                .param("calificacionNueva", nueva.calificacion())
                .param("observacionesAnteriores", anterior.observaciones())
                .param("observacionesNuevas", nueva.observaciones())
                .param("registradoEn", nueva.actualizadoEn())
                .update();
    }
}
