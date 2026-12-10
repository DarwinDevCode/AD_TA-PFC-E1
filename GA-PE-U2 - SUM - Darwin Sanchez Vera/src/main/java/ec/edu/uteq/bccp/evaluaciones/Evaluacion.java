package ec.edu.uteq.bccp.evaluaciones;

import java.time.OffsetDateTime;
import java.util.UUID;

record Evaluacion(UUID id, UUID solicitudId, UUID docenteId, double calificacion, String observaciones,
                  OffsetDateTime actualizadoEn) {}
