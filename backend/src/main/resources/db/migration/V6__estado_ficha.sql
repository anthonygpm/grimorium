CREATE TABLE estado_ficha (
    ficha_id        UUID PRIMARY KEY,
    mesa_id         UUID        NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    dono_id         UUID        REFERENCES usuarios (id),
    nome_personagem VARCHAR(80) NOT NULL,
    pv_atual        INTEGER     NOT NULL,
    pv_temporario   INTEGER     NOT NULL DEFAULT 0,
    recursos_gastos JSONB       NOT NULL DEFAULT '{}'::jsonb,
    atualizado_em   TIMESTAMPTZ NOT NULL,
    CONSTRAINT estado_ficha_pv_atual_nao_negativo CHECK (pv_atual >= 0),
    CONSTRAINT estado_ficha_pv_temp_nao_negativo  CHECK (pv_temporario >= 0)
);

CREATE INDEX estado_ficha_mesa_idx ON estado_ficha (mesa_id);
