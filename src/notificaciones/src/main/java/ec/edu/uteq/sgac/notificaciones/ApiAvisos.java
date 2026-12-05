package ec.edu.uteq.sgac.notificaciones;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/v1/notificaciones")
class ApiAvisos {
    private final Avisos avisos;
    ApiAvisos(Avisos avisos) { this.avisos = avisos; }

    @GetMapping
    Avisos.Pagina listar(@AuthenticationPrincipal Jwt jwt,
                         @RequestParam(name="page",defaultValue="0") int page,
                         @RequestParam(name="size",defaultValue="20") int size) {
        if (page < 0 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"page >= 0; size entre 1 y 100");
        if (jwt.getSubject() == null || jwt.getSubject().isBlank())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Token sin identidad");
        return avisos.listar(jwt.getSubject(),page,size);
    }
}
