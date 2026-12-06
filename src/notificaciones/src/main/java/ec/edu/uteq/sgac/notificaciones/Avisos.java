package ec.edu.uteq.sgac.notificaciones;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
class Avisos {
    private final JdbcClient jdbc;
    Avisos(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Transactional
    public boolean registrar(Evento e) {
        int nuevo = jdbc.sql("""
            INSERT INTO evento_procesado (id_evento) VALUES (:id)
            ON CONFLICT (id_evento) DO NOTHING
            """).param("id",e.idEvento()).update();
        if (nuevo == 0) return false;
        jdbc.sql("""
            INSERT INTO aviso (id, destinatario, tipo, titulo, mensaje, estado_entrega, intentos, fecha, referencia)
            VALUES (:id, :destinatario, :tipo, :titulo, :mensaje, 'ENVIADO_SIMULADO', 1, :fecha, :referencia)
            """).param("id",UUID.randomUUID()).param("destinatario",e.estudianteId())
                .param("tipo",Mensajeria.TIPO).param("titulo","Postulación recibida")
                .param("mensaje","Tu solicitud de ayudantía fue recibida.")
                .param("fecha",Timestamp.from(e.fechaHora())).param("referencia",e.postulacionId()).update();
        return true;
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Pagina listar(String destinatario, int page, int size) {
        long total = jdbc.sql("SELECT count(*) FROM aviso WHERE destinatario = :sub")
                .param("sub",destinatario).query(Long.class).single();
        List<Aviso> items = jdbc.sql("""
            SELECT id,tipo,titulo,mensaje,estado_entrega,fecha,referencia
            FROM aviso WHERE destinatario = :sub ORDER BY fecha DESC, id DESC
            LIMIT :limite OFFSET :inicio
            """).param("sub",destinatario).param("limite",size).param("inicio",(long)page*size)
                .query((rs,n) -> new Aviso(rs.getObject("id",UUID.class),rs.getString("tipo"),
                        rs.getString("titulo"),rs.getString("mensaje"),rs.getString("estado_entrega"),
                        rs.getTimestamp("fecha").toInstant(),rs.getObject("referencia",UUID.class))).list();
        return new Pagina(items,page,size,total,(total + size - 1)/size);
    }
    record Aviso(UUID id, String tipo, String titulo, String mensaje, String estadoEntrega, Instant fecha, UUID referencia) {}
    record Pagina(List<Aviso> contenido, int pagina, int tamano, long totalElementos, long totalPaginas) {}
}
