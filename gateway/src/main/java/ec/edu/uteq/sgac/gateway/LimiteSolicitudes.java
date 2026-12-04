package ec.edu.uteq.sgac.gateway;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Cuota en memoria por usuario (claim sub) y por IP en /auth/**. Solo es exacta con una
 * instancia del gateway (ADR-006); con varias, la cuota debe ir a un almacén compartido.
 */
@Component
class LimiteSolicitudes implements GlobalFilter, Ordered {
    private final Cache<String, Bucket> cubetas = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(100_000)
            .build();
    private final LimitesProperties limites;
    private final RespuestasProblema problemas;

    LimiteSolicitudes(LimitesProperties limites, RespuestasProblema problemas) {
        this.limites = limites;
        this.problemas = problemas;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        boolean autenticacion = exchange.getRequest().getPath().value().startsWith("/auth/");
        Mono<String> clave = autenticacion
                ? Mono.just("auth:" + ip(exchange))
                : exchange.getPrincipal().map(usuario -> "sub:" + usuario.getName())
                        .defaultIfEmpty("ip:" + ip(exchange));
        var cuota = autenticacion ? limites.autenticacion() : limites.usuario();

        return clave.flatMap(c -> {
            var consumo = cubetas.get(c, k -> nuevaCubeta(cuota)).tryConsumeAndReturnRemaining(1);
            if (consumo.isConsumed()) {
                return chain.filter(exchange);
            }
            long espera = TimeUnit.NANOSECONDS.toSeconds(consumo.getNanosToWaitForRefill()) + 1;
            exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(espera));
            return problemas.escribir(exchange, HttpStatus.TOO_MANY_REQUESTS,
                    "Superaste el límite de solicitudes. Intenta de nuevo en " + espera + " s.");
        });
    }

    @Override
    public int getOrder() {
        return -10;
    }

    private static Bucket nuevaCubeta(LimitesProperties.Cuota cuota) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(cuota.capacidad())
                        .refillGreedy(cuota.porMinuto(), Duration.ofMinutes(1))
                        .build())
                .build();
    }

    private static String ip(ServerWebExchange exchange) {
        InetSocketAddress remota = exchange.getRequest().getRemoteAddress();
        return remota == null || remota.getAddress() == null ? "desconocida" : remota.getAddress().getHostAddress();
    }
}
