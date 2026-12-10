package ec.edu.uteq.bccp.evaluaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = {
        "bccp.jwt.emisor=" + EvaluacionesApiTest.EMISOR,
        "bccp.jwt.secreto=" + EvaluacionesApiTest.SECRETO})
@AutoConfigureMockMvc
@Testcontainers
class EvaluacionesApiTest {
    static final String EMISOR = "bccp-usuarios";
    static final String SECRETO = "clave-de-prueba-para-firmar-tokens-hs256";
    private static final String EVALUACIONES = "/api/v1/evaluaciones";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17.9-alpine3.22");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void rechazaLaSolicitudSinToken() throws Exception {
        mvc.perform(get(EVALUACIONES))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Se requiere un token válido."));
    }

    @Test
    void rechazaTokensConOtraFirmaOVencidos() throws Exception {
        var docente = UUID.randomUUID();
        var otraFirma = token(docente, "otra-clave-que-no-conoce-el-microservicio", Instant.now().plusSeconds(600));
        var vencido = token(docente, SECRETO, Instant.now().minus(10, ChronoUnit.MINUTES));
        for (var invalido : new String[] {otraFirma, vencido}) {
            mvc.perform(get(EVALUACIONES).header(HttpHeaders.AUTHORIZATION, "Bearer " + invalido))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        }
    }

    @Test
    void registraYConsultaLaEvaluacionDelDocente() throws Exception {
        var solicitud = UUID.randomUUID();
        var docente = asignar(solicitud);
        var id = registrar(docente, solicitud, 8.75);

        mvc.perform(conToken(get(EVALUACIONES + "/" + id), docente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.solicitudId").value(solicitud.toString()))
                .andExpect(jsonPath("$.docenteId").value(docente.toString()))
                .andExpect(jsonPath("$.calificacion").value(8.75))
                .andExpect(jsonPath("$.observaciones").value("Aclarar la metodología."))
                .andExpect(jsonPath("$.actualizadoEn").isString());
    }

    @Test
    void rechazaUnaSegundaEvaluacionDelMismoDocente() throws Exception {
        var solicitud = UUID.randomUUID();
        var docente = asignar(solicitud);
        registrar(docente, solicitud, 7.0);

        mvc.perform(conToken(post(EVALUACIONES), docente).content(cuerpo(solicitud, 9.0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EVALUACION_DUPLICADA"));
    }

    @Test
    void noRegistraEnUnExpedienteDondeElDocenteNoIntegraElTribunal() throws Exception {
        mvc.perform(conToken(post(EVALUACIONES), UUID.randomUUID()).content(cuerpo(UUID.randomUUID(), 8.0)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
    }

    @Test
    void validaLaCalificacionYElFormatoDelCuerpo() throws Exception {
        var docente = UUID.randomUUID();
        mvc.perform(conToken(post(EVALUACIONES), docente).content(cuerpo(UUID.randomUUID(), 10.5)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"))
                .andExpect(jsonPath("$.detalles[0].campo").value("calificacion"));

        mvc.perform(conToken(post(EVALUACIONES), docente).content("{\"solicitudId\":\"abc\",\"calificacion\":8}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles[0].campo").value("solicitudId"));
    }

    @Test
    void ocultaLaEvaluacionAQuienNoIntegraElTribunal() throws Exception {
        var solicitud = UUID.randomUUID();
        var id = registrar(asignar(solicitud), solicitud, 8.0);

        mvc.perform(conToken(get(EVALUACIONES + "/" + id), UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
        mvc.perform(conToken(get(EVALUACIONES + "/no-es-un-uuid"), UUID.randomUUID()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles[0].campo").value("evaluacionId"));
    }

    @Test
    void corrigeLaCalificacionYRegistraElCambioEnLaBitacora() throws Exception {
        var solicitud = UUID.randomUUID();
        var docente = asignar(solicitud);
        var id = registrar(docente, solicitud, 8.75);

        mvc.perform(conToken(patch(EVALUACIONES + "/" + id), docente).content("{\"calificacion\":9.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calificacion").value(9.0))
                .andExpect(jsonPath("$.observaciones").value("Aclarar la metodología."));

        var cambios = jdbc.sql("SELECT calificacion_anterior, calificacion_nueva FROM bitacora_evaluacion "
                        + "WHERE evaluacion_id = :id")
                .param("id", UUID.fromString(id))
                .query((fila, n) -> new double[] {fila.getDouble(1), fila.getDouble(2)})
                .list();
        assertThat(cambios).hasSize(1);
        assertThat(cambios.getFirst()).containsExactly(8.75, 9.0);
    }

    @Test
    void rechazaUnaCorreccionSinCampos() throws Exception {
        var solicitud = UUID.randomUUID();
        var docente = asignar(solicitud);
        var id = registrar(docente, solicitud, 8.0);

        mvc.perform(conToken(patch(EVALUACIONES + "/" + id), docente).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
    }

    @Test
    void listaLasEvaluacionesDelExpedienteConPaginacion() throws Exception {
        var solicitud = UUID.randomUUID();
        var primero = asignar(solicitud);
        var segundo = asignar(solicitud);
        registrar(primero, solicitud, 8.0);
        var reciente = registrar(segundo, solicitud, 9.5);

        mvc.perform(conToken(get(EVALUACIONES), primero)
                        .param("solicitudId", solicitud.toString())
                        .param("pagina", "1")
                        .param("tamano", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.tamano").value(1))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.elementos", hasSize(1)))
                .andExpect(jsonPath("$.elementos[0].id").value(reciente));

        mvc.perform(conToken(get(EVALUACIONES), primero).param("pagina", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos", hasSize(0)));
    }

    @Test
    void validaLosParametrosDelListado() throws Exception {
        var docente = UUID.randomUUID();
        mvc.perform(conToken(get(EVALUACIONES), docente).param("tamano", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles[0].campo").value("tamano"));
        mvc.perform(conToken(get(EVALUACIONES), docente).param("solicitudId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicaLaSaludSinToken() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    private UUID asignar(UUID solicitud) {
        var docente = UUID.randomUUID();
        jdbc.sql("INSERT INTO tribunal_asignado (solicitud_id, docente_id) VALUES (:solicitud, :docente)")
                .param("solicitud", solicitud)
                .param("docente", docente)
                .update();
        return docente;
    }

    private String registrar(UUID docente, UUID solicitud, double calificacion) throws Exception {
        var respuesta = mvc.perform(conToken(post(EVALUACIONES), docente).content(cuerpo(solicitud, calificacion)))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith(EVALUACIONES + "/")))
                .andExpect(jsonPath("$.docenteId").value(docente.toString()))
                .andReturn();
        return JsonPath.read(respuesta.getResponse().getContentAsString(), "$.id");
    }

    private static String cuerpo(UUID solicitud, double calificacion) {
        return """
                {"solicitudId":"%s","calificacion":%s,"observaciones":"Aclarar la metodología."}
                """.formatted(solicitud, calificacion);
    }

    private static MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder solicitud, UUID docente)
            throws Exception {
        return solicitud.header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + token(docente, SECRETO, Instant.now().plus(10, ChronoUnit.MINUTES)))
                .contentType(MediaType.APPLICATION_JSON);
    }

    private static String token(UUID docente, String secreto, Instant vence) throws Exception {
        var datos = new JWTClaimsSet.Builder()
                .issuer(EMISOR)
                .subject(docente.toString())
                .issueTime(Date.from(vence.minus(15, ChronoUnit.MINUTES)))
                .expirationTime(Date.from(vence))
                .build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), datos);
        jwt.sign(new MACSigner(secreto.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
}
