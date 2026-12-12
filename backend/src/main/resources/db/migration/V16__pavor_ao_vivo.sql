-- Dado de pavor no estado ao vivo da ficha (faces; nulo = sem pavor), e o que ele fez em cada rolagem.
ALTER TABLE estado_ficha ADD COLUMN dado_de_pavor SMALLINT;

ALTER TABLE rolagens ADD COLUMN critico VARCHAR(10);
ALTER TABLE rolagens ADD COLUMN pavor_passos SMALLINT NOT NULL DEFAULT 0;
ALTER TABLE rolagens ADD COLUMN pavor_abracado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE rolagens ADD COLUMN pavor_vencido BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE historico_fichas DROP CONSTRAINT historico_fichas_tipo_valido;
ALTER TABLE historico_fichas ADD CONSTRAINT historico_fichas_tipo_valido CHECK (
    tipo IN ('PV', 'PV_TEMPORARIO', 'RECURSO', 'VALOR_BASE', 'FICHA', 'PAVOR')
);
