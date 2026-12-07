package ec.edu.uteq.sgac.postulaciones;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "sgac.outbox.enabled", havingValue = "true", matchIfMissing = true)
class PublicadorOutbox {
    private static final Logger LOG = LoggerFactory.getLogger(PublicadorOutbox.class);
    private final JdbcClient jdbc;
    private final RabbitTemplate rabbit;

    PublicadorOutbox(JdbcClient jdbc, RabbitTemplate rabbit) {
        this.jdbc = jdbc;
        this.rabbit = rabbit;
    }

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publicarSiguiente() {
        jdbc.sql("""
                SELECT id_evento, tipo, contenido::text FROM outbox_evento
                WHERE publicado_en IS NULL AND siguiente_intento <= now()
                ORDER BY siguiente_intento, fecha_hora, id_evento
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """).query((fila, numero) -> new Pendiente(fila.getObject(1, UUID.class),
                        fila.getString(2), fila.getString(3))).optional().ifPresent(this::publicar);
    }

    private void publicar(Pendiente evento) {
        if (confirmado(evento)) {
            jdbc.sql("UPDATE outbox_evento SET publicado_en = clock_timestamp() WHERE id_evento = :id")
                    .param("id", evento.id()).update();
        } else {
            jdbc.sql("""
                    UPDATE outbox_evento SET intentos = intentos + 1,
                    siguiente_intento = clock_timestamp() + interval '5 seconds' WHERE id_evento = :id
                    """).param("id", evento.id()).update();
        }
    }

    private boolean confirmado(Pendiente evento) {
        var correlacion = new CorrelationData(evento.id().toString());
        var mensaje = MessageBuilder.withBody(evento.contenido().getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json")
                .setMessageId(evento.id().toString())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        try {
            rabbit.send(Outbox.EXCHANGE, evento.tipo(), mensaje, correlacion);
            var confirmacion = correlacion.getFuture().get(2, TimeUnit.SECONDS);
            return confirmacion.isAck() && correlacion.getReturned() == null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (AmqpException | ExecutionException | TimeoutException ex) {
            LOG.warn("El evento {} queda pendiente de publicación ({})", evento.id(), ex.getClass().getSimpleName());
            return false;
        }
    }

    private record Pendiente(UUID id, String tipo, String contenido) {}
}
