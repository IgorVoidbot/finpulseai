-- S7-12 (R-33, D-08): versão da linha para a confirmação absoluta do saldo. A confirmação exige a versão observada
-- pelo cliente; se outro evento mudou a conta (lançamento, aporte, importação, edição), devolve conflito.
ALTER TABLE accounts ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
