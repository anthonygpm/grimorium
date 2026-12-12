-- Estilo dos dados escolhido por cada pessoa (nanquim, classico, galaxia, ornamentado-*).
ALTER TABLE usuarios ADD COLUMN estilo_dados VARCHAR(24) NOT NULL DEFAULT 'nanquim';

-- A rolagem guarda o estilo de quem rolou naquele momento: a mesa toda vê os dados como o autor escolheu.
ALTER TABLE rolagens ADD COLUMN autor_estilo_dados VARCHAR(24) NOT NULL DEFAULT 'nanquim';
