-- Foto do personagem (no lugar das letras). Guardada no próprio PostgreSQL: são imagens
-- pequenas (recortadas para 256x256 no navegador) e o projeto não tem armazenamento de arquivos.
CREATE TABLE fotos_fichas (
    ficha_id       UUID PRIMARY KEY REFERENCES fichas (id) ON DELETE CASCADE,
    tipo           VARCHAR(20)  NOT NULL,
    conteudo       BYTEA        NOT NULL,
    atualizada_em  TIMESTAMPTZ  NOT NULL
);

-- Versão da foto (milissegundos da última troca) para o front montar a URL e o cache funcionar.
ALTER TABLE fichas ADD COLUMN foto_versao BIGINT;
ALTER TABLE estado_ficha ADD COLUMN foto_versao BIGINT;
