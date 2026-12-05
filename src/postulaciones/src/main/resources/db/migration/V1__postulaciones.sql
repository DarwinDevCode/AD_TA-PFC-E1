CREATE TABLE convocatoria (
    id uuid PRIMARY KEY,
    asignatura text NOT NULL,
    requisitos jsonb NOT NULL CHECK (jsonb_typeof(requisitos) = 'array'),
    cupos integer NOT NULL CHECK (cupos > 0),
    fecha_inicio timestamptz NOT NULL,
    fecha_fin timestamptz NOT NULL CHECK (fecha_fin > fecha_inicio)
);

CREATE TABLE postulacion (
    id uuid PRIMARY KEY,
    convocatoria_id uuid NOT NULL REFERENCES convocatoria(id),
    estudiante_id text NOT NULL,
    documentos jsonb NOT NULL CHECK (jsonb_typeof(documentos) = 'array' AND jsonb_array_length(documentos) > 0),
    estado text NOT NULL,
    validacion text NOT NULL,
    fecha_registro timestamptz NOT NULL,
    CONSTRAINT postulacion_convocatoria_estudiante UNIQUE (convocatoria_id, estudiante_id)
);

CREATE TABLE historial_estado (
    id uuid PRIMARY KEY,
    postulacion_id uuid NOT NULL REFERENCES postulacion(id),
    actor_id text NOT NULL,
    estado_anterior text,
    estado_nuevo text NOT NULL,
    fecha_hora timestamptz NOT NULL
);

CREATE TABLE outbox_evento (
    id_evento uuid PRIMARY KEY,
    tipo text NOT NULL,
    contenido jsonb NOT NULL,
    fecha_hora timestamptz NOT NULL,
    publicado_en timestamptz,
    siguiente_intento timestamptz NOT NULL,
    intentos integer NOT NULL DEFAULT 0 CHECK (intentos >= 0)
);

CREATE INDEX outbox_pendientes ON outbox_evento (siguiente_intento, fecha_hora, id_evento)
    WHERE publicado_en IS NULL;
