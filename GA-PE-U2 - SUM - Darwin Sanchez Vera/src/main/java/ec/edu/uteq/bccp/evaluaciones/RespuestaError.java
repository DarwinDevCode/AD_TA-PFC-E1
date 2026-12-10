package ec.edu.uteq.bccp.evaluaciones;

import java.util.List;

record RespuestaError(String codigo, String mensaje, List<Detalle> detalles) {
    record Detalle(String campo, String motivo) {}
}
