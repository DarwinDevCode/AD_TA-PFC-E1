CREATE TABLE tribunal_asignado (
    solicitud_id uuid NOT NULL,
    docente_id uuid NOT NULL,
    PRIMARY KEY (solicitud_id, docente_id)
);

CREATE INDEX tribunal_por_docente ON tribunal_asignado (docente_id);

CREATE TABLE evaluacion (
    id uuid PRIMARY KEY,
    solicitud_id uuid NOT NULL,
    docente_id uuid NOT NULL,
    calificacion double precision NOT NULL CHECK (calificacion BETWEEN 0 AND 10),
    observaciones varchar(1000) NOT NULL,
    actualizado_en timestamptz NOT NULL,
    CONSTRAINT evaluacion_solicitud_docente UNIQUE (solicitud_id, docente_id),
    FOREIGN KEY (solicitud_id, docente_id) REFERENCES tribunal_asignado (solicitud_id, docente_id)
);

CREATE INDEX evaluacion_orden ON evaluacion (actualizado_en DESC, id);

CREATE TABLE bitacora_evaluacion (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    evaluacion_id uuid NOT NULL REFERENCES evaluacion (id),
    usuario_id uuid NOT NULL,
    calificacion_anterior double precision NOT NULL,
    calificacion_nueva double precision NOT NULL,
    observaciones_anteriores varchar(1000) NOT NULL,
    observaciones_nuevas varchar(1000) NOT NULL,
    registrado_en timestamptz NOT NULL
);
