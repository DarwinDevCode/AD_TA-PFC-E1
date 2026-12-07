package ec.edu.uteq.sgac.notificaciones;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EventoTest {
    private final ObjectMapper json = new ObjectMapper();
    private static final String EVENTO = """
        {"idEvento":"bde381e0-2b76-4d76-a690-8873cf0c4b91","tipo":"postulacion.estado-cambiado",
         "version":1,"fechaHora":"2026-12-03T15:04:05Z","productor":"postulaciones",
         "datos":{"postulacionId":"57021344-bbc4-4fd0-841c-e73b5b22a108",
         "convocatoriaId":"1ca8f327-73fc-4166-a092-36c3d29c9511","estudianteId":"estudiante-prueba",
         "estadoAnterior":null,"estadoNuevo":"ENVIADA","validacion":"PENDIENTE"}}
        """;
    @Test void eventoValido() throws Exception {
        assertEquals("estudiante-prueba",Evento.leer(json.readTree(EVENTO)).estudianteId());
    }
    @Test void versionIncorrecta() {
        assertThrows(IllegalArgumentException.class,() -> Evento.leer(json.readTree(EVENTO.replace("\"version\":1","\"version\":2"))));
    }
    @Test void estadoIncorrecto() {
        assertThrows(IllegalArgumentException.class,() -> Evento.leer(json.readTree(EVENTO.replace("ENVIADA","RECHAZADA"))));
    }
    @Test void sinIdentidad() {
        assertThrows(IllegalArgumentException.class,() -> Evento.leer(json.readTree(EVENTO.replace("estudiante-prueba",""))));
    }
}
