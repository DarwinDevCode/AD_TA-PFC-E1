package ec.edu.uteq.sgac.notificaciones;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
record Evento(UUID idEvento, UUID postulacionId, String estudianteId, Instant fechaHora) {
    static Evento leer(JsonNode nodo) {
        campos(nodo, Set.of("idEvento","tipo","version","fechaHora","productor","datos"));
        if (!Mensajeria.TIPO.equals(texto(nodo,"tipo")) ||
            !nodo.path("version").isIntegralNumber() || !nodo.path("version").canConvertToInt() ||
            nodo.path("version").intValue() != 1 || !"postulaciones".equals(texto(nodo,"productor"))) {
            throw new IllegalArgumentException("Evento o versión no admitidos");
        }
        JsonNode datos = nodo.path("datos");
        campos(datos, Set.of("postulacionId","convocatoriaId","estudianteId","estadoAnterior","estadoNuevo","validacion"));
        if (!datos.path("estadoAnterior").isNull() || !"ENVIADA".equals(texto(datos,"estadoNuevo"))
                || !"PENDIENTE".equals(texto(datos,"validacion"))) {
            throw new IllegalArgumentException("Transición fuera de la PoC");
        }
        uuid(datos,"convocatoriaId");
        String fecha = texto(nodo,"fechaHora");
        if (!fecha.endsWith("Z")) throw new IllegalArgumentException("Fecha no UTC");
        return new Evento(uuid(nodo,"idEvento"), uuid(datos,"postulacionId"),
                texto(datos,"estudianteId"), Instant.parse(fecha));
    }
    private static void campos(JsonNode nodo, Set<String> esperados) {
        if (nodo == null || !nodo.isObject() || nodo.size() != esperados.size()
                || !esperados.stream().allMatch(nodo::has)) {
            throw new IllegalArgumentException("Campos de evento incorrectos");
        }
    }
    private static String texto(JsonNode nodo, String campo) {
        JsonNode v = nodo.path(campo);
        if (!v.isTextual() || v.textValue().isBlank()) throw new IllegalArgumentException("Campo inválido: " + campo);
        return v.textValue();
    }
    private static UUID uuid(JsonNode nodo, String campo) {
        String valor = texto(nodo,campo);
        UUID id = UUID.fromString(valor);
        if (!id.toString().equalsIgnoreCase(valor)) throw new IllegalArgumentException("UUID inválido");
        return id;
    }
}
