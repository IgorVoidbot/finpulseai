-- FinPulse AI — Sprint 3: catálogo de ativos, carteira, aportes e snapshots de mercado.
-- Convenções (PRD §6.2): dinheiro NUMERIC(19,2); taxas NUMERIC(12,8) em FRAÇÃO (0.15 = 15%);
-- quantidades NUMERIC(19,8); preços NUMERIC(19,2).

-- Alocação-alvo por classe (PRD §4.2 R2). Frações que somam 1.
ALTER TABLE financial_profiles
    ADD COLUMN target_fixed_income NUMERIC(12, 8) NOT NULL DEFAULT 0.60000000,
    ADD COLUMN target_equity       NUMERIC(12, 8) NOT NULL DEFAULT 0.25000000,
    ADD COLUMN target_reits        NUMERIC(12, 8) NOT NULL DEFAULT 0.15000000,
    ADD CONSTRAINT ck_profile_target_allocation CHECK (
        target_fixed_income >= 0 AND target_equity >= 0 AND target_reits >= 0
        AND target_fixed_income + target_equity + target_reits = 1);

-- Catálogo curado (modo educacional, PRD §8). Ativos de renda variável são EXEMPLOS ILUSTRATIVOS da classe.
--   asset_class: RESERVE_LIQUID (reserva, liquidez diária) | FIXED_INCOME | EQUITY | REIT (FII)
--   kind: TREASURY | CDB | ETF | STOCK | FII. Só ETF/STOCK/FII têm cotação (Brapi) e quantidade inteira.
--   ticker: sem sufixo F (a cotação do fracionário é a mesma do lote padrão).
--   priority: ordem curada de escolha dentro da classe/setor — nunca o preço (armadilha do preço nominal).
CREATE TABLE asset_catalog (
    ticker      VARCHAR(20) PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    asset_class VARCHAR(20)  NOT NULL,
    kind        VARCHAR(10)  NOT NULL,
    sector      VARCHAR(40)  NOT NULL,
    description VARCHAR(300) NOT NULL,
    priority    SMALLINT     NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_asset_class CHECK (asset_class IN ('RESERVE_LIQUID', 'FIXED_INCOME', 'EQUITY', 'REIT')),
    CONSTRAINT ck_asset_kind CHECK (kind IN ('TREASURY', 'CDB', 'ETF', 'STOCK', 'FII')),
    CONSTRAINT ck_asset_ticker_upper CHECK (ticker = upper(ticker))
);

INSERT INTO asset_catalog (ticker, name, asset_class, kind, sector, description, priority) VALUES
 ('TESOURO-SELIC', 'Tesouro Selic', 'RESERVE_LIQUID', 'TREASURY', 'GOVERNMENT',
  'Título público que acompanha a Selic, com liquidez diária. Indicado para reserva de emergência.', 10),
 ('CDB-DI-LIQ', 'CDB 100% do CDI com liquidez diária', 'RESERVE_LIQUID', 'CDB', 'BANKING',
  'Depósito bancário que rende o CDI, com resgate a qualquer momento e cobertura do FGC.', 20),
 ('TESOURO-IPCA', 'Tesouro IPCA+', 'FIXED_INCOME', 'TREASURY', 'GOVERNMENT',
  'Título público que protege da inflação no longo prazo. O preço oscila antes do vencimento.', 10),
 ('BOVA11', 'iShares Ibovespa', 'EQUITY', 'ETF', 'BROAD_MARKET_BR',
  'Fundo de índice que replica o Ibovespa: dezenas de empresas brasileiras em uma cota.', 10),
 ('IVVB11', 'iShares S&P 500', 'EQUITY', 'ETF', 'INTERNATIONAL',
  'Fundo de índice com as 500 maiores empresas dos EUA, exposto ao dólar.', 20),
 ('SMAL11', 'iShares Small Cap', 'EQUITY', 'ETF', 'SMALL_CAPS',
  'Fundo de índice de empresas brasileiras de menor porte.', 30),
 ('DIVO11', 'It Now IDIV', 'EQUITY', 'ETF', 'DIVIDENDS',
  'Fundo de índice de empresas que pagam bons dividendos.', 40),
 ('ITUB4', 'Itaú Unibanco PN', 'EQUITY', 'STOCK', 'FINANCIAL', 'Banco. Setor financeiro.', 50),
 ('WEGE3', 'WEG ON', 'EQUITY', 'STOCK', 'INDUSTRIAL', 'Motores e equipamentos elétricos. Setor industrial.', 60),
 ('TAEE11', 'Taesa Unit', 'EQUITY', 'STOCK', 'UTILITIES', 'Transmissão de energia. Setor elétrico.', 70),
 ('VALE3', 'Vale ON', 'EQUITY', 'STOCK', 'MATERIALS', 'Mineração. Setor de materiais básicos.', 80),
 ('PETR4', 'Petrobras PN', 'EQUITY', 'STOCK', 'ENERGY', 'Petróleo e gás. Setor de energia.', 90),
 ('ABEV3', 'Ambev ON', 'EQUITY', 'STOCK', 'CONSUMER', 'Bebidas. Setor de consumo.', 100),
 ('KNRI11', 'Kinea Renda Imobiliária', 'REIT', 'FII', 'HYBRID_RE',
  'FII de tijolo com galpões logísticos e escritórios.', 10),
 ('HGLG11', 'CSHG Logística', 'REIT', 'FII', 'LOGISTICS', 'FII de galpões logísticos.', 20),
 ('XPML11', 'XP Malls', 'REIT', 'FII', 'SHOPPING_MALLS', 'FII de participações em shopping centers.', 30),
 ('KNCR11', 'Kinea Rendimentos Imobiliários', 'REIT', 'FII', 'RE_RECEIVABLES',
  'FII de papel: investe em CRIs atrelados ao CDI.', 40),
 ('HGRU11', 'CSHG Renda Urbana', 'REIT', 'FII', 'URBAN_RETAIL',
  'FII de imóveis de varejo urbano e educação.', 50);

-- Posições da carteira. Renda variável: quantidade inteira. Renda fixa: quantidade nula, valor = custo
-- (simplificação documentada: sem marcação a mercado no MVP). A reserva fica na conta RESERVE, não aqui.
CREATE TABLE portfolio_positions (
    id         UUID PRIMARY KEY,
    user_id    UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    ticker     VARCHAR(20)    NOT NULL REFERENCES asset_catalog (ticker),
    quantity   NUMERIC(19, 8),
    total_cost NUMERIC(19, 2) NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uk_positions_user_ticker UNIQUE (user_id, ticker),
    CONSTRAINT ck_positions_non_negative CHECK (total_cost >= 0 AND (quantity IS NULL OR quantity >= 0))
);
CREATE INDEX ix_positions_user ON portfolio_positions (user_id);

-- Aportes confirmados pelo usuário ("Já investi esse valor").
CREATE TABLE contributions (
    id                UUID PRIMARY KEY,
    user_id           UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    contribution_date DATE           NOT NULL,
    total_amount      NUMERIC(19, 2) NOT NULL,
    from_account_id   UUID REFERENCES accounts (id) ON DELETE SET NULL,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_contributions_positive CHECK (total_amount > 0)
);
CREATE INDEX ix_contributions_user ON contributions (user_id, contribution_date DESC);

CREATE TABLE contribution_items (
    id              UUID PRIMARY KEY,
    contribution_id UUID           NOT NULL REFERENCES contributions (id) ON DELETE CASCADE,
    ticker          VARCHAR(20)    NOT NULL REFERENCES asset_catalog (ticker),
    amount          NUMERIC(19, 2) NOT NULL,
    quantity        NUMERIC(19, 8),
    unit_price      NUMERIC(19, 2),
    CONSTRAINT ck_contribution_items_positive CHECK (amount > 0)
);

-- Último valor conhecido de cada indicador/cotação: fallback quando BCB/Brapi estão fora (S3-01/S3-02).
--   kind: INDICATOR (code = SELIC_ANNUAL | CDI_ANNUAL | IPCA_12M, value em fração) | QUOTE (code = ticker, value = preço)
CREATE TABLE market_snapshots (
    kind           VARCHAR(12)    NOT NULL,
    code           VARCHAR(20)    NOT NULL,
    value          NUMERIC(19, 8) NOT NULL,
    reference_date DATE           NOT NULL,
    fetched_at     TIMESTAMPTZ    NOT NULL,
    PRIMARY KEY (kind, code),
    CONSTRAINT ck_snapshot_kind CHECK (kind IN ('INDICATOR', 'QUOTE'))
);
