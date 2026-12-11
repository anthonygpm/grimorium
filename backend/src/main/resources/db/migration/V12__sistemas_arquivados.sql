-- Sistema arquivado não aparece ao criar mesa; as mesas que já usam continuam normais.
ALTER TABLE sistemas ADD COLUMN arquivado BOOLEAN NOT NULL DEFAULT FALSE;
