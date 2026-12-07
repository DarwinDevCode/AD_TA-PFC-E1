package ec.edu.uteq.sgac.notificaciones;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
@Configuration
class Seguridad {
    @Bean
    SecurityFilterChain api(HttpSecurity http, ObjectMapper json) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(r -> r.requestMatchers(HttpMethod.GET,"/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET,"/api/v1/notificaciones").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(e -> e.accessDeniedHandler((req,res,ex) -> problema(json,req,res,403,"Acceso denegado")))
                .oauth2ResourceServer(o -> o.jwt(j -> {}).authenticationEntryPoint((req,res,ex) -> {
                    res.setHeader("WWW-Authenticate","Bearer");
                    problema(json,req,res,401,"Se requiere un token válido");
                })).build();
    }
    private static void problema(ObjectMapper json, HttpServletRequest req, HttpServletResponse res,
                                 int status,String detalle) throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(res.getOutputStream(),Map.of("type","about:blank","title",HttpStatus.valueOf(status).getReasonPhrase(),
                "status",status,"detail",detalle,"instance",req.getRequestURI()));
    }
}
