CREATE TABLE convites (
    id           UUID PRIMARY KEY,
    mesa_id      UUID        NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    token        VARCHAR(64) NOT NULL UNIQUE,
    criado_em    TIMESTAMPTZ NOT NULL,
    revogado_em  TIMESTAMPTZ
);

-- Cada mesa tem no máximo um convite ativo por vez.
CREATE UNIQUE INDEX convites_ativo_por_mesa
    ON convites (mesa_id)
    WHERE revogado_em IS NULL;
