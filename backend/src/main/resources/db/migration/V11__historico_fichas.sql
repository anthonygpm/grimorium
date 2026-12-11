CREATE TABLE historico_fichas (
    id              UUID PRIMARY KEY,
    mesa_id         UUID         NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    ficha_id        UUID         NOT NULL REFERENCES fichas (id) ON DELETE CASCADE,
    autor_id        UUID         NOT NULL REFERENCES usuarios (id),
    autor_nome      VARCHAR(40)  NOT NULL,
    tipo            VARCHAR(24)  NOT NULL,
    campo           VARCHAR(64)  NOT NULL,
    valor_anterior  VARCHAR(120),
    valor_novo      VARCHAR(120),
    detalhe         VARCHAR(200),
    ocorrido_em     TIMESTAMPTZ  NOT NULL,
    CONSTRAINT historico_fichas_tipo_valido CHECK (
        tipo IN ('PV', 'PV_TEMPORARIO', 'RECURSO', 'VALOR_BASE', 'FICHA')
    )
);

CREATE INDEX historico_fichas_ficha_ocorrido_idx
    ON historico_fichas (ficha_id, ocorrido_em DESC);
