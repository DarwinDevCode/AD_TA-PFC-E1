package ec.edu.uteq.sgac.postulaciones;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
class Convocatoria {
    @Id
    UUID id;
    String asignatura;
    @JdbcTypeCode(SqlTypes.JSON)
    List<String> requisitos;
    int cupos;
    Instant fechaInicio;
    Instant fechaFin;

    protected Convocatoria() {}

    Convocatoria(ConvocatoriasApi.NuevaConvocatoria datos) {
        id = UUID.randomUUID();
        asignatura = datos.asignatura();
        requisitos = List.copyOf(datos.requisitos());
        cupos = datos.cupos();
        fechaInicio = datos.fechaInicio();
        fechaFin = datos.fechaFin();
    }

    boolean admitePostulaciones(Instant momento) {
        return !momento.isBefore(fechaInicio) && momento.isBefore(fechaFin);
    }
}
