CREATE TABLE commission_rules
(
    id               UUID PRIMARY KEY,
    scope            VARCHAR(20) NOT NULL,
    instructor_id    UUID REFERENCES users (id),
    course_id        UUID REFERENCES courses (id),
    platform_percent NUMERIC(5, 2) NOT NULL CHECK (platform_percent BETWEEN 0 AND 100),
    valid_from       TIMESTAMPTZ NOT NULL,
    valid_until      TIMESTAMPTZ,
    created_by       UUID,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_commission_rules_lookup ON commission_rules (scope, instructor_id, course_id);

INSERT INTO commission_rules (id, scope, platform_percent, valid_from, created_at, updated_at)
VALUES ('01900000-0000-7000-8000-0000000000c1', 'DEFAULT', 30.00, '2020-01-01', now(), now());

CREATE TABLE instructor_payouts
(
    id            UUID PRIMARY KEY,
    instructor_id UUID        NOT NULL REFERENCES users (id),
    amount_minor  BIGINT      NOT NULL CHECK (amount_minor > 0),
    currency      VARCHAR(3)     NOT NULL,
    status        VARCHAR(20) NOT NULL,
    period_end    TIMESTAMPTZ NOT NULL,
    run_key       VARCHAR(60) NOT NULL,
    provider_ref  VARCHAR(100),
    failure_reason TEXT,
    paid_at       TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    version       BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (instructor_id, run_key)
);

CREATE TABLE instructor_ledger_entries
(
    id               UUID PRIMARY KEY,
    instructor_id    UUID        NOT NULL REFERENCES users (id),
    entry_type       VARCHAR(30) NOT NULL,
    amount_minor     BIGINT      NOT NULL, -- signed: credits positive, debits negative
    gross_minor      BIGINT      NOT NULL DEFAULT 0,
    platform_fee_minor BIGINT    NOT NULL DEFAULT 0,
    tax_minor        BIGINT      NOT NULL DEFAULT 0,
    currency         VARCHAR(3)     NOT NULL,
    reference        VARCHAR(120) NOT NULL, -- idempotency reference (e.g. order item id, payout id)
    order_id         UUID,
    course_id        UUID,
    payout_id        UUID REFERENCES instructor_payouts (id),
    description      VARCHAR(300),
    available_at     TIMESTAMPTZ NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (entry_type, reference)
);
CREATE INDEX idx_ledger_instructor ON instructor_ledger_entries (instructor_id, created_at DESC);

CREATE TABLE payout_reconciliations
(
    id              UUID PRIMARY KEY,
    payout_id       UUID        NOT NULL REFERENCES instructor_payouts (id),
    provider_status VARCHAR(40) NOT NULL,
    provider_amount_minor BIGINT,
    matched         BOOLEAN     NOT NULL,
    notes           TEXT,
    checked_at      TIMESTAMPTZ NOT NULL
);

CREATE TABLE subscription_plans
(
    id             UUID PRIMARY KEY,
    code           VARCHAR(40)  NOT NULL UNIQUE,
    name           VARCHAR(120) NOT NULL,
    description    TEXT,
    billing_period VARCHAR(10)  NOT NULL,
    price_minor    BIGINT       NOT NULL CHECK (price_minor > 0),
    currency       VARCHAR(3)      NOT NULL DEFAULT 'INR',
    tier           INT          NOT NULL DEFAULT 1,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE entitlement_rules
(
    id          UUID PRIMARY KEY,
    plan_id     UUID        NOT NULL REFERENCES subscription_plans (id) ON DELETE CASCADE,
    category_id UUID REFERENCES categories (id), -- NULL = all subscription-eligible courses
    created_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE subscriptions
(
    id                   UUID PRIMARY KEY,
    user_id              UUID        NOT NULL REFERENCES users (id),
    plan_id              UUID        NOT NULL REFERENCES subscription_plans (id),
    pending_plan_id      UUID REFERENCES subscription_plans (id),
    status               VARCHAR(20) NOT NULL,
    current_period_start TIMESTAMPTZ,
    current_period_end   TIMESTAMPTZ,
    grace_until          TIMESTAMPTZ,
    cancel_at_period_end BOOLEAN     NOT NULL DEFAULT FALSE,
    cancelled_at         TIMESTAMPTZ,
    renewal_reminder_sent_for TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL,
    updated_at           TIMESTAMPTZ NOT NULL,
    version              BIGINT      NOT NULL DEFAULT 0
);
-- At most one live subscription per user.
CREATE UNIQUE INDEX ux_subscriptions_live_user ON subscriptions (user_id) WHERE status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAST_DUE');
CREATE INDEX idx_subscriptions_period_end ON subscriptions (status, current_period_end);

CREATE TABLE subscription_events
(
    id              UUID PRIMARY KEY,
    subscription_id UUID        NOT NULL REFERENCES subscriptions (id) ON DELETE CASCADE,
    event_type      VARCHAR(40) NOT NULL,
    plan_id         UUID,
    payment_id      UUID,
    amount_minor    BIGINT,
    tax_minor       BIGINT,
    idempotency_key VARCHAR(120) UNIQUE,
    details         TEXT,
    occurred_at     TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_subscription_events_sub ON subscription_events (subscription_id, occurred_at);

INSERT INTO subscription_plans (id, code, name, description, billing_period, price_minor, tier, created_at, updated_at) VALUES
    ('01900000-0000-7000-8000-0000000000a1', 'PLUS_MONTHLY', 'Plus Monthly', 'Unlimited access to all subscription-eligible courses', 'MONTHLY', 49900, 1, now(), now()),
    ('01900000-0000-7000-8000-0000000000a2', 'PLUS_ANNUAL', 'Plus Annual', 'Unlimited access, billed annually (save ~33%)', 'ANNUAL', 399900, 1, now(), now());
INSERT INTO entitlement_rules (id, plan_id, category_id, created_at) VALUES
    ('01900000-0000-7000-8000-0000000000b1', '01900000-0000-7000-8000-0000000000a1', NULL, now()),
    ('01900000-0000-7000-8000-0000000000b2', '01900000-0000-7000-8000-0000000000a2', NULL, now());
