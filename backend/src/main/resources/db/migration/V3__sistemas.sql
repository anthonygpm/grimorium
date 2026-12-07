CREATE TABLE sistemas (
    id            UUID PRIMARY KEY,
    -- Identificador legível e estável do sistema (ex.: dnd5e), vindo da própria definição.
    slug          VARCHAR(40)  NOT NULL UNIQUE,
    nome          VARCHAR(80)  NOT NULL,
    versao        VARCHAR(20)  NOT NULL,
    definicao     JSONB        NOT NULL,
    -- Nulo para sistemas embutidos (carregados pela própria aplicação).
    autor_id      UUID         REFERENCES usuarios (id),
    criado_em     TIMESTAMPTZ  NOT NULL,
    atualizado_em TIMESTAMPTZ  NOT NULL
);
