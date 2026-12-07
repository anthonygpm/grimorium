CREATE TABLE mesas (
    id           UUID PRIMARY KEY,
    nome         VARCHAR(80) NOT NULL,
    sistema_slug VARCHAR(40) NOT NULL,
    criado_em    TIMESTAMPTZ NOT NULL
);

CREATE TABLE participacoes (
    id         UUID PRIMARY KEY,
    mesa_id    UUID        NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    usuario_id UUID        NOT NULL REFERENCES usuarios (id),
    papel      VARCHAR(16) NOT NULL,
    entrou_em  TIMESTAMPTZ NOT NULL,
    CONSTRAINT participacoes_papel_valido CHECK (papel IN ('MESTRE', 'JOGADOR')),
    CONSTRAINT participacoes_usuario_unico UNIQUE (mesa_id, usuario_id)
);

-- Cada mesa tem no máximo um único mestre.
CREATE UNIQUE INDEX participacoes_um_mestre_por_mesa
    ON participacoes (mesa_id)
    WHERE papel = 'MESTRE';

CREATE INDEX participacoes_usuario_idx ON participacoes (usuario_id);
