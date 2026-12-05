package ec.edu.uteq.sgac.postulaciones;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class Seguridad {
    @Bean
    SecurityFilterChain api(HttpSecurity http, ObjectMapper json) throws Exception {
        var conversor = new JwtAuthenticationConverter();
        conversor.setJwtGrantedAuthoritiesConverter(Seguridad::roles);
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rutas -> rutas
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/convocatorias").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/convocatorias").hasRole("coordinador")
                        .requestMatchers(HttpMethod.POST, "/api/v1/postulaciones").hasRole("estudiante")
                        .requestMatchers(HttpMethod.GET, "/api/v1/postulaciones/*").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(errores -> errores.accessDeniedHandler((req, res, ex) ->
                        escribirError(json, req, res, HttpStatus.FORBIDDEN, "No tienes permiso para esta operación.")))
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(conversor))
                        .authenticationEntryPoint((req, res, ex) -> {
                            res.setHeader("WWW-Authenticate", "Bearer");
                            escribirError(json, req, res, HttpStatus.UNAUTHORIZED, "Se requiere un token válido.");
                        }))
                .build();
    }

    static Collection<GrantedAuthority> roles(Jwt jwt) {
        if (!(jwt.getClaim("realm_access") instanceof Map<?, ?> access)
                || !(access.get("roles") instanceof Collection<?> realmRoles)) {
            return List.of();
        }
        List<GrantedAuthority> roles = new ArrayList<>();
        for (var rol : realmRoles) {
            if (rol instanceof String nombre && !nombre.isBlank()) {
                roles.add(new SimpleGrantedAuthority("ROLE_" + nombre));
            }
        }
        return List.copyOf(roles);
    }

    private static void escribirError(ObjectMapper json, HttpServletRequest req, HttpServletResponse res,
                                      HttpStatus status, String detalle) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(res.getOutputStream(), ErroresApi.problema(req, status, detalle));
    }
}
