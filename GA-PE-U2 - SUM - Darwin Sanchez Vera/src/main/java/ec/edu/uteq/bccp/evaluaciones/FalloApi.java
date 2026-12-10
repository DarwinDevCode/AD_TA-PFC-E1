package ec.edu.uteq.bccp.evaluaciones;

import java.util.List;
import org.springframework.http.HttpStatus;

class FalloApi extends RuntimeException {
    final HttpStatus estado;
    final RespuestaError cuerpo;

    private FalloApi(HttpStatus estado, String codigo, String mensaje, List<RespuestaError.Detalle> detalles) {
        super(mensaje);
        this.estado = estado;
        this.cuerpo = new RespuestaError(codigo, mensaje, detalles);
    }

    static FalloApi solicitudInvalida(List<RespuestaError.Detalle> detalles) {
        return new FalloApi(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "Revisa los datos de entrada.", detalles);
    }

    static FalloApi noAutenticado() {
        return new FalloApi(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Se requiere un token válido.", null);
    }

    static FalloApi noEncontrado() {
        return new FalloApi(HttpStatus.NOT_FOUND, "RECURSO_NO_ENCONTRADO",
                "El recurso solicitado no está disponible.", null);
    }

    static FalloApi evaluacionDuplicada() {
        return new FalloApi(HttpStatus.CONFLICT, "EVALUACION_DUPLICADA",
                "El docente ya registró una evaluación para este expediente.", null);
    }

    static FalloApi errorInterno() {
        return new FalloApi(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO",
                "No se pudo completar la operación.", null);
    }
}
