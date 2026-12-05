package ec.edu.uteq.sgac.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Escribe los errores del gateway en formato RFC 9457. Como filtro, guarda la ruta que pidió
 * el usuario: en el respaldo (forward:) la ruta de la solicitud ya es la interna.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RespuestasProblema implements WebFilter {
    private static final String RUTA_PEDIDA = RespuestasProblema.class.getName() + ".rutaPedida";
    private final ObjectMapper json;

    RespuestasProblema(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        exchange.getAttributes().putIfAbsent(RUTA_PEDIDA, exchange.getRequest().getPath().value());
        return chain.filter(exchange);
    }

    ProblemDetail crear(ServerWebExchange exchange, HttpStatus estado, String detalle) {
        var problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        String ruta = exchange.getAttributeOrDefault(RUTA_PEDIDA, exchange.getRequest().getPath().value());
        problema.setInstance(URI.create(ruta));
        return problema;
    }

    Mono<Void> escribir(ServerWebExchange exchange, HttpStatus estado, String detalle) {
        var respuesta = exchange.getResponse();
        byte[] cuerpo;
        try {
            cuerpo = json.writeValueAsBytes(crear(exchange, estado, detalle));
        } catch (JsonProcessingException ex) {
            return Mono.error(ex);
        }
        respuesta.setStatusCode(estado);
        respuesta.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return respuesta.writeWith(Mono.just(respuesta.bufferFactory().wrap(cuerpo)));
    }
}
