package ec.edu.uteq.sgac.postulaciones;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class Outbox {
    static final String EXCHANGE = "sgac.eventos";
    static final String TIPO_ALTA = "postulacion.estado-cambiado";

    private final JdbcClient jdbc;
    private final ObjectMapper json;

    Outbox(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    void registrarAlta(Postulacion postulacion) {
        var datos = json.createObjectNode()
                .put("postulacionId", postulacion.id.toString())
                .put("convocatoriaId", postulacion.convocatoriaId.toString())
                .put("estudianteId", postulacion.estudianteId)
                .putNull("estadoAnterior")
                .put("estadoNuevo", postulacion.estado)
                .put("validacion", postulacion.validacion);
        var id = UUID.randomUUID();
        var evento = new Evento(id, TIPO_ALTA, 1, postulacion.fechaRegistro, "postulaciones", datos);
        try {
            jdbc.sql("""
                    INSERT INTO outbox_evento (id_evento, tipo, contenido, fecha_hora, siguiente_intento)
                    VALUES (:id, :tipo, CAST(:contenido AS jsonb), :fecha, :fecha)
                    """).param("id", id).param("tipo", TIPO_ALTA)
                    .param("contenido", json.writeValueAsString(evento))
                    .param("fecha", Timestamp.from(postulacion.fechaRegistro)).update();
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo serializar el evento de alta.", ex);
        }
    }

    record Evento(UUID idEvento, String tipo, int version, Instant fechaHora, String productor,
                  com.fasterxml.jackson.databind.JsonNode datos) {}
}

@Configuration
class Mensajeria {
    @Bean
    TopicExchange intercambio() {
        return new TopicExchange(Outbox.EXCHANGE, true, false);
    }
}
