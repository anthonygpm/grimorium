CREATE TABLE rolagens (
    id            UUID PRIMARY KEY,
    mesa_id       UUID        NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    autor_id      UUID        NOT NULL REFERENCES usuarios (id),
    autor_nome    VARCHAR(40) NOT NULL,
    ficha_id      UUID,
    chave_campo   VARCHAR(64),
    rotulo        VARCHAR(80),
    expressao     VARCHAR(64) NOT NULL,
    modo          VARCHAR(16) NOT NULL,
    origem        VARCHAR(16) NOT NULL DEFAULT 'SITE',
    dados_rolados JSONB       NOT NULL,
    modificador   INTEGER     NOT NULL DEFAULT 0,
    total         INTEGER     NOT NULL,
    secreta       BOOLEAN     NOT NULL DEFAULT FALSE,
    criado_em     TIMESTAMPTZ NOT NULL,
    CONSTRAINT rolagens_modo_valido CHECK (modo IN ('NORMAL', 'VANTAGEM', 'DESVANTAGEM')),
    CONSTRAINT rolagens_origem_valida CHECK (origem IN ('SITE', 'TTS'))
);

CREATE INDEX rolagens_mesa_criado_idx ON rolagens (mesa_id, criado_em DESC);
