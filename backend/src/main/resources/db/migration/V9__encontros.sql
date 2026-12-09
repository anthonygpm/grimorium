CREATE TABLE encontros (
    id            UUID         PRIMARY KEY,
    mesa_id       UUID         NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    nome          VARCHAR(80)  NOT NULL,
    rodada        INTEGER      NOT NULL DEFAULT 1,
    indice_turno  INTEGER      NOT NULL DEFAULT 0,
    ativo         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL,
    encerrado_em  TIMESTAMPTZ
);

CREATE UNIQUE INDEX encontros_ativo_por_mesa
    ON encontros (mesa_id)
    WHERE ativo = TRUE;

CREATE TABLE combatentes (
    id                UUID         PRIMARY KEY,
    encontro_id       UUID         NOT NULL REFERENCES encontros (id) ON DELETE CASCADE,
    ficha_id          UUID,
    nome              VARCHAR(80)  NOT NULL,
    npc               BOOLEAN      NOT NULL DEFAULT FALSE,
    iniciativa        INTEGER      NOT NULL,
    bonus_iniciativa  INTEGER      NOT NULL DEFAULT 0,
    ordem             INTEGER      NOT NULL
);

CREATE INDEX combatentes_por_encontro
    ON combatentes (encontro_id, ordem);
