-- Fichas de personagem (jogadores) e de NPC (sem dono). Só os valores base ficam
-- salvos; tudo o que é calculado vem do motor de regras com a definição do sistema da mesa.
CREATE TABLE fichas (
    id            UUID PRIMARY KEY,
    mesa_id       UUID        NOT NULL REFERENCES mesas (id) ON DELETE CASCADE,
    dono_id       UUID        REFERENCES usuarios (id),
    nome          VARCHAR(80) NOT NULL,
    valores_base  JSONB       NOT NULL DEFAULT '{}'::jsonb,
    criado_em     TIMESTAMPTZ NOT NULL,
    atualizado_em TIMESTAMPTZ NOT NULL
);

CREATE INDEX fichas_mesa_idx ON fichas (mesa_id);

-- Estados ao vivo criados antes desta migração (pelo POST /estados antigo) viram fichas
-- com valores padrão, para a chave estrangeira abaixo não falhar em bancos existentes.
INSERT INTO fichas (id, mesa_id, dono_id, nome, valores_base, criado_em, atualizado_em)
SELECT ficha_id, mesa_id, dono_id, nome_personagem, '{}'::jsonb, atualizado_em, atualizado_em
FROM estado_ficha;

ALTER TABLE estado_ficha
    ADD CONSTRAINT estado_ficha_ficha_fk FOREIGN KEY (ficha_id) REFERENCES fichas (id) ON DELETE CASCADE;
