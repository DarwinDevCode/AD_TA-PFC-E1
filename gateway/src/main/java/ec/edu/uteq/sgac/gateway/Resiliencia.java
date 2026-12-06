package ec.edu.uteq.sgac.gateway;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

@Configuration
class Resiliencia {

    @Bean
    Customizer<ReactiveResilience4JCircuitBreakerFactory> disyuntorPorServicio(
            @Value("${sgac.resiliencia.tiempo-espera}") Duration tiempoEspera) {
        return fabrica -> fabrica.configureDefault(servicio -> new Resilience4JConfigBuilder(servicio)
                .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(tiempoEspera).build())
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowSize(10)
                        .minimumNumberOfCalls(5)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(Duration.ofSeconds(30))
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .build())
                .build());
    }

    // El DNS de Docker tarda unos 4 s en responder por un contenedor detenido; sin este límite,
    // la falla de resolución consume todo el tiempo del disyuntor.
    @Bean
    HttpClientCustomizer esperaDns(@Value("${sgac.resiliencia.espera-dns}") Duration esperaDns) {
        return cliente -> cliente.resolver(dns -> dns.queryTimeout(esperaDns));
    }

    @RestController
    static class Respaldo {
        private final RespuestasProblema problemas;

        Respaldo(RespuestasProblema problemas) {
            this.problemas = problemas;
        }

        @RequestMapping("/respaldo/servicio-no-disponible")
        ResponseEntity<ProblemDetail> servicioNoDisponible(ServerWebExchange exchange) {
            var problema = problemas.crear(exchange, HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio no está disponible en este momento. Intenta de nuevo en unos minutos.");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problema);
        }
    }
}
