package ec.edu.uteq.sgac.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(properties = {
        "SGAC_ISSUER_EXTERNO=http://localhost:8080/auth/realms/sgac",
        "SGAC_JWKS_INTERNO=http://keycloak.invalid/auth/realms/sgac/protocol/openid-connect/certs",
        "SGAC_URI_KEYCLOAK=http://keycloak.invalid:8080",
        "SGAC_URI_POSTULACIONES=http://postulaciones.invalid:8081",
        "SGAC_URI_NOTIFICACIONES=http://notificaciones.invalid:8085",
        "sgac.limites.usuario.capacidad=3",
        "sgac.limites.usuario.por-minuto=3"
})
@AutoConfigureWebTestClient(timeout = "15s")
class GatewayTests {

    @Autowired
    WebTestClient cliente;

    @Test
    void sinTokenRespondeNoAutorizadoEnProblemJson() {
        cliente.get().uri("/api/v1/convocatorias")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.title").isNotEmpty()
                .jsonPath("$.detail").isNotEmpty()
                .jsonPath("$.instance").isEqualTo("/api/v1/convocatorias");
    }

    @Test
    void tokenMalFormadoRespondeNoAutorizado() {
        cliente.get().uri("/api/v1/postulaciones/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer no-es-un-jwt")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void servicioCaidoRespondeNoDisponibleEnMenosDeTresSegundos() {
        long inicio = System.nanoTime();
        cliente.mutateWith(mockJwt().jwt(jwt -> jwt.subject("estudiante-caido")))
                .get().uri("/api/v1/notificaciones")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.instance").isEqualTo("/api/v1/notificaciones");
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofMillis(3500));
    }

    @Test
    void cuotaAgotadaRespondeDemasiadasSolicitudesConRetryAfter() {
        var conToken = cliente.mutateWith(mockJwt().jwt(jwt -> jwt.subject("estudiante-cuota")));
        for (int i = 0; i < 3; i++) {
            conToken.get().uri("/api/v1/notificaciones").exchange().expectStatus().isEqualTo(503);
        }
        conToken.get().uri("/api/v1/notificaciones")
                .exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().exists(HttpHeaders.RETRY_AFTER)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.status").isEqualTo(429);
    }

    @Test
    void rutaNoDeclaradaRespondeProhibidoConToken() {
        cliente.mutateWith(mockJwt())
                .get().uri("/respaldo/servicio-no-disponible")
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void saludEsPublica() {
        cliente.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }
}
