package ec.edu.uteq.sgac.postulaciones;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
class Postulacion {
    static final String ENVIADA = "ENVIADA";
    static final String PENDIENTE = "PENDIENTE";

    @Id
    UUID id;
    UUID convocatoriaId;
    String estudianteId;
    @JdbcTypeCode(SqlTypes.JSON)
    List<PostulacionesApi.Documento> documentos;
    String estado;
    String validacion;
    Instant fechaRegistro;

    protected Postulacion() {}

    Postulacion(PostulacionesApi.NuevaPostulacion datos, String estudianteId, Instant fechaRegistro) {
        this.id = UUID.randomUUID();
        this.convocatoriaId = datos.convocatoriaId();
        this.estudianteId = estudianteId;
        this.documentos = List.copyOf(datos.documentos());
        this.fechaRegistro = fechaRegistro;
        this.estado = ENVIADA;
        this.validacion = PENDIENTE;
    }
}
