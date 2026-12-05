package ec.edu.uteq.sgac.notificaciones;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
@Component
class Consumidor {
    private static final Logger LOG = LoggerFactory.getLogger(Consumidor.class);
    private final ObjectMapper json;
    private final Avisos avisos;
    Consumidor(ObjectMapper json, Avisos avisos) { this.json = json; this.avisos = avisos; }

    @RabbitListener(queues = Mensajeria.COLA)
    public void recibir(Message mensaje) throws java.io.IOException {
        Evento evento = Evento.leer(json.readTree(mensaje.getBody()));
        if (avisos.registrar(evento)) {
            LOG.info("Correo simulado: aviso creado para evento {}", evento.idEvento());
        }
    }
}
