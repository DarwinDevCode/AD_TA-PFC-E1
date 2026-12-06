package ec.edu.uteq.sgac.notificaciones;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
class Mensajeria {
    static final String EXCHANGE = "sgac.eventos";
    static final String COLA = "notificaciones.avisos";
    static final String DLX = "sgac.eventos.dlx";
    static final String DLQ = "notificaciones.avisos.dlq";
    static final String TIPO = "postulacion.estado-cambiado";

    @Bean
    Declarables topologia() {
        TopicExchange eventos = new TopicExchange(EXCHANGE, true, false);
        TopicExchange descartes = new TopicExchange(DLX, true, false);
        Queue cola = QueueBuilder.durable(COLA)
                .deadLetterExchange(DLX).deadLetterRoutingKey(DLQ).build();
        Queue dlq = QueueBuilder.durable(DLQ).build();
        return new Declarables(eventos, descartes, cola, dlq,
                BindingBuilder.bind(cola).to(eventos).with(TIPO),
                BindingBuilder.bind(dlq).to(descartes).with(DLQ));
    }
}
