package ec.edu.uteq.bccp.evaluaciones;

import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RegistroEvaluaciones {
    private final Evaluaciones evaluaciones;

    RegistroEvaluaciones(Evaluaciones evaluaciones) {
        this.evaluaciones = evaluaciones;
    }

    EvaluacionesApi.PaginaEvaluaciones listar(UUID usuario, int pagina, int tamano, UUID solicitud) {
        if (solicitud != null && !evaluaciones.integraTribunal(solicitud, usuario)) {
            throw FalloApi.noEncontrado();
        }
        long desplazamiento = (long) (pagina - 1) * tamano;
        return new EvaluacionesApi.PaginaEvaluaciones(pagina, tamano, evaluaciones.contar(usuario, solicitud),
                evaluaciones.listar(usuario, solicitud, tamano, desplazamiento));
    }

    Evaluacion consultar(UUID id, UUID usuario) {
        return evaluaciones.buscar(id, usuario, false).orElseThrow(FalloApi::noEncontrado);
    }

    Evaluacion registrar(EvaluacionesApi.EvaluacionCreate datos, UUID docente) {
        if (!evaluaciones.integraTribunal(datos.solicitudId(), docente)) {
            throw FalloApi.noEncontrado();
        }
        try {
            return evaluaciones.insertar(datos.solicitudId(), docente, datos.calificacion(),
                    Objects.requireNonNullElse(datos.observaciones(), ""));
        } catch (DuplicateKeyException ex) {
            throw FalloApi.evaluacionDuplicada();
        }
    }

    @Transactional
    Evaluacion corregir(UUID id, EvaluacionesApi.EvaluacionUpdate cambios, UUID usuario) {
        var anterior = evaluaciones.buscar(id, usuario, true).orElseThrow(FalloApi::noEncontrado);
        var nueva = evaluaciones.actualizar(id,
                Objects.requireNonNullElse(cambios.calificacion(), anterior.calificacion()),
                Objects.requireNonNullElse(cambios.observaciones(), anterior.observaciones()));
        evaluaciones.registrarCambio(anterior, nueva, usuario);
        return nueva;
    }
}
