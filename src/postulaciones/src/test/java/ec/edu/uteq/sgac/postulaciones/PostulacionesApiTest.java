package ec.edu.uteq.sgac.postulaciones;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost/test",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost/test/jwks"
})
@AutoConfigureMockMvc
@Testcontainers
class PostulacionesApiTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17.7");

    static final String USUARIO_BROKER = "sgac-pruebas";
    static final String CLAVE_BROKER = UUID.randomUUID().toString();

    @Container
    static final GenericContainer<?> BROKER = new GenericContainer<>("rabbitmq:4.2.2-management")
            .withEnv("RABBITMQ_DEFAULT_USER", USUARIO_BROKER)
            .withEnv("RABBITMQ_DEFAULT_PASS", CLAVE_BROKER)
            .withExposedPorts(5672)
            .waitingFor(Wait.forListeningPort());

    @DynamicPropertySource
    static void conectarInfraestructura(DynamicPropertyRegistry propiedades) {
        propiedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propiedades.add("spring.datasource.username", POSTGRES::getUsername);
        propiedades.add("spring.datasource.password", POSTGRES::getPassword);
        propiedades.add("spring.rabbitmq.host", BROKER::getHost);
        propiedades.add("spring.rabbitmq.port", () -> BROKER.getMappedPort(5672));
        propiedades.add("spring.rabbitmq.username", () -> USUARIO_BROKER);
        propiedades.add("spring.rabbitmq.password", () -> CLAVE_BROKER);
    }

    @Autowired MockMvc api;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient jdbc;
    @Autowired RabbitAdmin admin;
    @Autowired RabbitTemplate rabbit;

    @Test
    void creaYConsultaPostulacionYGuardaEventoSinBroker() throws Exception {
        var convocatoria = convocatoriaAbierta();
        String location = api.perform(post("/api/v1/postulaciones").with(estudiante("est-uno"))
                        .contentType(MediaType.APPLICATION_JSON).content(postulacion(convocatoria)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ENVIADA"))
                .andExpect(jsonPath("$.validacion").value("PENDIENTE"))
                .andExpect(jsonPath("$.estudianteId").value("est-uno"))
                .andReturn().getResponse().getHeader("Location");
        api.perform(get(location).with(estudiante("est-uno"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.documentos[0].nombre").value("Certificado"));
        var evento = jdbc.sql("""
                SELECT contenido::text FROM outbox_evento
                WHERE publicado_en IS NULL AND contenido->'datos'->>'postulacionId' = :id
                """).param("id", location.substring(location.lastIndexOf('/') + 1)).query(String.class).single();
        var contenido = json.readTree(evento);
        assertThat(contenido.get("tipo").asText()).isEqualTo("postulacion.estado-cambiado");
        assertThat(contenido.get("datos").get("estadoAnterior").isNull()).isTrue();
        assertThat(contenido.get("datos").get("convocatoriaId").asText()).isEqualTo(convocatoria.toString());
        api.perform(get(location).with(estudiante("otro")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        api.perform(get(location).with(coordinador())).andExpect(status().isOk());
    }

    @Test
    void rechazaDuplicadoSinOtroEvento() throws Exception {
        var convocatoria = convocatoriaAbierta();
        for (int codigo : List.of(201, 409)) {
            var respuesta = api.perform(post("/api/v1/postulaciones").with(estudiante("mismo"))
                    .contentType(MediaType.APPLICATION_JSON).content(postulacion(convocatoria)))
                    .andExpect(status().is(codigo));
            if (codigo == 409) {
                respuesta.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            }
        }
        assertThat(jdbc.sql("""
                SELECT count(*) FROM outbox_evento WHERE contenido->'datos'->>'convocatoriaId' = :convocatoria
                """).param("convocatoria", convocatoria.toString()).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void rechazaSinJwtYConCamposInvalidos() throws Exception {
        api.perform(post("/api/v1/postulaciones").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.instance").value("/api/v1/postulaciones"));
        api.perform(post("/api/v1/postulaciones").with(estudiante("est-uno"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores").isArray());
    }

    @Test
    void rechazaFueraDePlazoYConvocatoriaInexistente() throws Exception {
        var ahora = Instant.now();
        var cerrada = crearConvocatoria(ahora.minusSeconds(120), ahora.minusSeconds(60));
        api.perform(post("/api/v1/postulaciones").with(estudiante("est-uno"))
                        .contentType(MediaType.APPLICATION_JSON).content(postulacion(cerrada)))
                .andExpect(status().isUnprocessableEntity());
        api.perform(post("/api/v1/postulaciones").with(estudiante("est-uno"))
                        .contentType(MediaType.APPLICATION_JSON).content(postulacion(UUID.randomUUID())))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazaConvocatoriaConFechasInvertidas() throws Exception {
        var ahora = Instant.now();
        var datos = json.writeValueAsString(Map.of("asignatura", "Aplicaciones distribuidas",
                "requisitos", List.of(), "cupos", 1, "fechaInicio", ahora, "fechaFin", ahora.minusSeconds(1)));
        api.perform(post("/api/v1/convocatorias").with(coordinador())
                        .contentType(MediaType.APPLICATION_JSON).content(datos))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errores").isNotEmpty());
    }

    @Test
    void listaConvocatoriasPaginadas() throws Exception {
        convocatoriaAbierta();
        api.perform(get("/api/v1/convocatorias").param("size", "1").with(estudiante("est-uno")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido.length()").value(1))
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamano").value(1));
    }

    @Test
    void conservaElEventoDuranteUnaCaidaYLoPublicaAlRecuperarElBroker() throws Exception {
        var convocatoria = convocatoriaAbierta();
        String nombreCola = "qa." + UUID.randomUUID();
        var cola = new Queue(nombreCola, true);
        var intercambio = new TopicExchange(Outbox.EXCHANGE, true, false);
        admin.declareExchange(intercambio);
        admin.declareQueue(cola);
        admin.declareBinding(BindingBuilder.bind(cola).to(intercambio).with(Outbox.TIPO_ALTA));

        String idPostulacion;
        UUID idEvento;
        try {
            try {
                assertThat(BROKER.execInContainer("rabbitmqctl", "stop_app").getExitCode()).isZero();
                var respuesta = api.perform(post("/api/v1/postulaciones").with(estudiante("est-caida"))
                                .contentType(MediaType.APPLICATION_JSON).content(postulacion(convocatoria)))
                        .andExpect(status().isCreated()).andReturn().getResponse();
                idPostulacion = json.readTree(respuesta.getContentAsString()).get("id").asText();
                idEvento = jdbc.sql("""
                        SELECT id_evento FROM outbox_evento
                        WHERE publicado_en IS NULL AND contenido->'datos'->>'postulacionId' = :id
                        """).param("id", idPostulacion).query(UUID.class).single();
                await().atMost(Duration.ofSeconds(35)).untilAsserted(() ->
                        assertThat(jdbc.sql("SELECT intentos FROM outbox_evento WHERE id_evento = :id")
                                .param("id", idEvento).query(Integer.class).single()).isPositive());
            } finally {
                assertThat(BROKER.execInContainer("rabbitmqctl", "start_app").getExitCode()).isZero();
            }

            Message evento = await().atMost(Duration.ofSeconds(40)).ignoreExceptions().until(
                    () -> rabbit.receive(nombreCola),
                    mensaje -> mensaje != null && idEvento.toString().equals(mensaje.getMessageProperties().getMessageId()));
            assertThat(json.readTree(evento.getBody()).get("datos").get("postulacionId").asText())
                    .isEqualTo(idPostulacion);
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                    assertThat(jdbc.sql("SELECT publicado_en IS NOT NULL FROM outbox_evento WHERE id_evento = :id")
                            .param("id", idEvento).query(Boolean.class).single()).isTrue());
        } finally {
            admin.deleteQueue(nombreCola);
        }
    }

    private UUID convocatoriaAbierta() throws Exception {
        var ahora = Instant.now();
        return crearConvocatoria(ahora.minusSeconds(60), ahora.plusSeconds(600));
    }

    private UUID crearConvocatoria(Instant inicio, Instant fin) throws Exception {
        var body = json.writeValueAsString(Map.of("asignatura", "Aplicaciones distribuidas",
                "requisitos", List.of("Certificado"), "cupos", 2, "fechaInicio", inicio, "fechaFin", fin));
        var respuesta = api.perform(post("/api/v1/convocatorias").with(coordinador())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return UUID.fromString(json.readTree(respuesta.getContentAsString()).get("id").asText());
    }

    private String postulacion(UUID convocatoria) throws Exception {
        return json.writeValueAsString(Map.of("convocatoriaId", convocatoria,
                "documentos", List.of(Map.of("nombre", "Certificado", "referencia", "doc-sintetico"))));
    }

    private static RequestPostProcessor estudiante(String sub) {
        return jwt().jwt(token -> token.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_estudiante"));
    }

    private static RequestPostProcessor coordinador() {
        return jwt().jwt(token -> token.subject("coord-prueba"))
                .authorities(new SimpleGrantedAuthority("ROLE_coordinador"));
    }
}
