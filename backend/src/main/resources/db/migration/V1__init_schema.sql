-- FinPulse AI — schema inicial (Sprint 1)
-- Convenções (PRD §6.2): dinheiro NUMERIC(19,2); taxas/percentuais NUMERIC(12,8);
-- enums como VARCHAR + CHECK; tudo que pertence ao usuário cai em cascata (exclusão LGPD).

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lower CHECK (email = lower(email))
);

-- Perfil financeiro (1:1 com users). Campos de onboarding são anuláveis até o usuário preencher.
CREATE TABLE financial_profiles (
    user_id                     UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    net_salary                  NUMERIC(19, 2),
    payday                      SMALLINT,
    -- Estimativas mensais de gasto essencial (fallback do motor quando há pouco histórico — PRD §4.1)
    estimate_groceries_monthly  NUMERIC(19, 2),
    estimate_meals_monthly      NUMERIC(19, 2),
    estimate_transport_monthly  NUMERIC(19, 2),
    estimate_health_monthly     NUMERIC(19, 2),
    -- Parâmetros do Saldo Livre e do alocador
    reserve_months              SMALLINT       NOT NULL DEFAULT 3,
    safety_floor                NUMERIC(19, 2) NOT NULL DEFAULT 50.00,
    safety_percent              NUMERIC(12, 8) NOT NULL DEFAULT 0.10000000,
    min_contribution            NUMERIC(19, 2) NOT NULL DEFAULT 10.00,
    updated_at                  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_profile_payday CHECK (payday IS NULL OR payday BETWEEN 1 AND 31),
    CONSTRAINT ck_profile_reserve_months CHECK (reserve_months BETWEEN 3 AND 12),
    CONSTRAINT ck_profile_safety_percent CHECK (safety_percent BETWEEN 0 AND 1),
    CONSTRAINT ck_profile_non_negative CHECK (
        (net_salary IS NULL OR net_salary >= 0)
        AND (estimate_groceries_monthly IS NULL OR estimate_groceries_monthly >= 0)
        AND (estimate_meals_monthly IS NULL OR estimate_meals_monthly >= 0)
        AND (estimate_transport_monthly IS NULL OR estimate_transport_monthly >= 0)
        AND (estimate_health_monthly IS NULL OR estimate_health_monthly >= 0)
        AND safety_floor >= 0
        AND min_contribution >= 0
    )
);

-- Contas: CHECKING entra no Saldo Livre; RESERVE nunca entra (PRD §4.1); CREDIT_CARD tem ciclo de fatura.
CREATE TABLE accounts (
    id                 UUID PRIMARY KEY,
    user_id            UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name               VARCHAR(80)    NOT NULL,
    type               VARCHAR(20)    NOT NULL,
    balance            NUMERIC(19, 2) NOT NULL DEFAULT 0,
    balance_updated_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    closing_day        SMALLINT,
    due_day            SMALLINT,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_accounts_type CHECK (type IN ('CHECKING', 'RESERVE', 'CREDIT_CARD', 'INVESTMENT')),
    CONSTRAINT ck_accounts_card_days CHECK (
        (type = 'CREDIT_CARD' AND closing_day BETWEEN 1 AND 31 AND due_day BETWEEN 1 AND 31)
        OR (type <> 'CREDIT_CARD' AND closing_day IS NULL AND due_day IS NULL)
    )
);
CREATE INDEX ix_accounts_user ON accounts (user_id);

CREATE TABLE import_batches (
    id              UUID PRIMARY KEY,
    user_id         UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    account_id      UUID        NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    format          VARCHAR(10) NOT NULL,
    imported_count  INTEGER     NOT NULL,
    duplicate_count INTEGER     NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_import_format CHECK (format IN ('CSV', 'OFX'))
);
CREATE INDEX ix_import_batches_user ON import_batches (user_id);

-- Transações. amount é assinado: negativo = saída, positivo = entrada.
CREATE TABLE transactions (
    id                     UUID PRIMARY KEY,
    user_id                UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    account_id             UUID           NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    import_batch_id        UUID REFERENCES import_batches (id) ON DELETE SET NULL,
    occurred_on            DATE           NOT NULL,
    amount                 NUMERIC(19, 2) NOT NULL,
    description            VARCHAR(500)   NOT NULL,
    normalized_description VARCHAR(500)   NOT NULL,
    category               VARCHAR(30)    NOT NULL,
    category_source        VARCHAR(20)    NOT NULL,
    source                 VARCHAR(10)    NOT NULL,
    external_id            VARCHAR(255),
    -- Chave de deduplicação por conta: "OFX:<FITID>", "CSV:<sha256>" ou "MANUAL:<uuid>" (PRD §11)
    dedup_key              VARCHAR(300)   NOT NULL,
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uk_transactions_dedup UNIQUE (account_id, dedup_key),
    CONSTRAINT ck_transactions_amount_nonzero CHECK (amount <> 0),
    CONSTRAINT ck_transactions_source CHECK (source IN ('MANUAL', 'CSV', 'OFX')),
    CONSTRAINT ck_transactions_category_source CHECK (category_source IN ('DEFAULT_RULE', 'USER_RULE', 'MANUAL', 'NONE')),
    CONSTRAINT ck_transactions_category CHECK (category IN (
        'INCOME', 'GROCERIES', 'MEALS', 'TRANSPORT', 'HEALTH', 'BILLS', 'EDUCATION', 'LEISURE',
        'SHOPPING', 'CREDIT_CARD_PAYMENT', 'TRANSFER', 'INVESTMENT', 'OTHER', 'UNCATEGORIZED'))
);
CREATE INDEX ix_transactions_user_date ON transactions (user_id, occurred_on DESC);
CREATE INDEX ix_transactions_user_category ON transactions (user_id, category);

-- Contas fixas recorrentes (CRUD na S2-02). payment_method = CREDIT_CARD não é deduzida em C (PRD §4.1).
CREATE TABLE recurring_bills (
    id             UUID PRIMARY KEY,
    user_id        UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name           VARCHAR(80)    NOT NULL,
    amount         NUMERIC(19, 2) NOT NULL,
    due_day        SMALLINT       NOT NULL,
    payment_method VARCHAR(20)    NOT NULL,
    match_keyword  VARCHAR(100),
    active         BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_bills_amount CHECK (amount > 0),
    CONSTRAINT ck_bills_due_day CHECK (due_day BETWEEN 1 AND 31),
    CONSTRAINT ck_bills_payment_method CHECK (payment_method IN ('ACCOUNT', 'CREDIT_CARD'))
);
CREATE INDEX ix_bills_user ON recurring_bills (user_id);

-- Regras aprendidas com correções do usuário (têm prioridade sobre as regras padrão).
CREATE TABLE categorization_rules (
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    keyword    VARCHAR(100) NOT NULL,
    category   VARCHAR(30)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_rules_user_keyword UNIQUE (user_id, keyword),
    CONSTRAINT ck_rules_keyword_normalized CHECK (keyword = upper(keyword) AND length(keyword) >= 3)
);
