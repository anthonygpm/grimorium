CREATE TABLE usuarios (
    id            UUID PRIMARY KEY,
    nome_exibicao VARCHAR(40)  NOT NULL,
    email         VARCHAR(255) UNIQUE,
    senha_hash    VARCHAR(255),
    discord_id    VARCHAR(32)  UNIQUE,
    criado_em     TIMESTAMPTZ  NOT NULL,
    -- Toda conta precisa de pelo menos uma forma de login.
    CONSTRAINT usuarios_forma_de_login CHECK (senha_hash IS NOT NULL OR discord_id IS NOT NULL),
    -- Login por senha exige e-mail.
    CONSTRAINT usuarios_senha_exige_email CHECK (senha_hash IS NULL OR email IS NOT NULL)
);
