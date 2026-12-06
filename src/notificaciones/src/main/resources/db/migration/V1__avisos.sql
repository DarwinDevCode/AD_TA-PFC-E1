CREATE TABLE evento_procesado (
    id_evento UUID PRIMARY KEY,
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE aviso (
    id UUID PRIMARY KEY,
    destinatario TEXT NOT NULL,
    tipo TEXT NOT NULL,
    titulo TEXT NOT NULL,
    mensaje TEXT NOT NULL,
    estado_entrega TEXT NOT NULL CHECK (estado_entrega = 'ENVIADO_SIMULADO'),
    intentos INTEGER NOT NULL CHECK (intentos >= 1),
    fecha TIMESTAMPTZ NOT NULL,
    referencia UUID NOT NULL
);
CREATE INDEX aviso_destinatario_fecha ON aviso (destinatario, fecha DESC, id DESC);
