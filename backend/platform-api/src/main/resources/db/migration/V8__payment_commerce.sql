CREATE TABLE payments
(
    id                  UUID PRIMARY KEY,
    reference_type      VARCHAR(20)  NOT NULL,
    reference_id        UUID         NOT NULL,
    user_id             UUID         NOT NULL,
    provider            VARCHAR(20)  NOT NULL,
    provider_order_id   VARCHAR(100) NOT NULL UNIQUE,
    provider_payment_id VARCHAR(100) UNIQUE,
    amount_minor        BIGINT       NOT NULL CHECK (amount_minor > 0),
    refunded_minor      BIGINT       NOT NULL DEFAULT 0,
    currency            VARCHAR(3)      NOT NULL,
    status              VARCHAR(30)  NOT NULL,
    method              VARCHAR(30),
    failure_reason      TEXT,
    captured_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    version             BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_payments_reference ON payments (reference_type, reference_id);
CREATE INDEX idx_payments_status_created ON payments (status, created_at);

CREATE TABLE webhook_events
(
    id            UUID PRIMARY KEY,
    provider      VARCHAR(20)  NOT NULL,
    event_id      VARCHAR(150) NOT NULL,
    event_type    VARCHAR(80)  NOT NULL,
    payload       TEXT         NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    error         TEXT,
    received_at   TIMESTAMPTZ  NOT NULL,
    processed_at  TIMESTAMPTZ,
    UNIQUE (provider, event_id)
);

CREATE TABLE carts
(
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL UNIQUE REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);

CREATE TABLE cart_items
(
    id         UUID PRIMARY KEY,
    cart_id    UUID        NOT NULL REFERENCES carts (id) ON DELETE CASCADE,
    course_id  UUID REFERENCES courses (id),
    bundle_id  UUID,
    added_at   TIMESTAMPTZ NOT NULL,
    CHECK ((course_id IS NULL) <> (bundle_id IS NULL))
);
CREATE UNIQUE INDEX ux_cart_items_course ON cart_items (cart_id, course_id) WHERE course_id IS NOT NULL;
CREATE UNIQUE INDEX ux_cart_items_bundle ON cart_items (cart_id, bundle_id) WHERE bundle_id IS NOT NULL;

CREATE TABLE bundles
(
    id          UUID PRIMARY KEY,
    slug        VARCHAR(160) NOT NULL UNIQUE,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    price_minor BIGINT       NOT NULL CHECK (price_minor >= 0),
    currency    VARCHAR(3)      NOT NULL DEFAULT 'INR',
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE bundle_courses
(
    bundle_id UUID NOT NULL REFERENCES bundles (id) ON DELETE CASCADE,
    course_id UUID NOT NULL REFERENCES courses (id),
    PRIMARY KEY (bundle_id, course_id)
);
ALTER TABLE cart_items ADD CONSTRAINT fk_cart_items_bundle FOREIGN KEY (bundle_id) REFERENCES bundles (id);

CREATE TABLE coupons
(
    id                UUID PRIMARY KEY,
    code              VARCHAR(40) NOT NULL,
    discount_type     VARCHAR(10) NOT NULL,
    discount_value    BIGINT      NOT NULL CHECK (discount_value > 0),
    max_redemptions   INT,
    redemptions_count INT         NOT NULL DEFAULT 0,
    per_user_limit    INT         NOT NULL DEFAULT 1,
    min_order_minor   BIGINT      NOT NULL DEFAULT 0,
    course_id         UUID REFERENCES courses (id),
    instructor_id     UUID REFERENCES users (id),
    valid_from        TIMESTAMPTZ NOT NULL,
    valid_until       TIMESTAMPTZ,
    active            BOOLEAN     NOT NULL DEFAULT TRUE,
    created_by        UUID,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    version           BIGINT      NOT NULL DEFAULT 0,
    CHECK (discount_type IN ('PERCENT', 'FIXED')),
    CHECK (discount_type <> 'PERCENT' OR discount_value <= 100)
);
CREATE UNIQUE INDEX ux_coupons_code ON coupons (upper(code));

CREATE TABLE promotions
(
    id               UUID PRIMARY KEY,
    name             VARCHAR(120) NOT NULL,
    discount_percent INT          NOT NULL CHECK (discount_percent BETWEEN 1 AND 90),
    category_id      UUID REFERENCES categories (id),
    starts_at        TIMESTAMPTZ  NOT NULL,
    ends_at          TIMESTAMPTZ  NOT NULL,
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    CHECK (ends_at > starts_at)
);

CREATE TABLE orders
(
    id              UUID PRIMARY KEY,
    order_number    VARCHAR(30)  NOT NULL UNIQUE,
    user_id         UUID         NOT NULL REFERENCES users (id),
    idempotency_key VARCHAR(100) NOT NULL,
    status          VARCHAR(30)  NOT NULL,
    subtotal_minor  BIGINT       NOT NULL,
    discount_minor  BIGINT       NOT NULL,
    tax_minor       BIGINT       NOT NULL,
    total_minor     BIGINT       NOT NULL CHECK (total_minor >= 0),
    refunded_minor  BIGINT       NOT NULL DEFAULT 0,
    currency        VARCHAR(3)      NOT NULL,
    coupon_id       UUID REFERENCES coupons (id),
    coupon_code     VARCHAR(40),
    payment_id      UUID REFERENCES payments (id),
    paid_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    UNIQUE (user_id, idempotency_key)
);
CREATE INDEX idx_orders_user ON orders (user_id, created_at DESC);
CREATE INDEX idx_orders_status_created ON orders (status, created_at);

CREATE TABLE order_items
(
    id               UUID PRIMARY KEY,
    order_id         UUID         NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    course_id        UUID         NOT NULL REFERENCES courses (id),
    bundle_id        UUID REFERENCES bundles (id),
    instructor_id    UUID         NOT NULL REFERENCES users (id),
    title            VARCHAR(200) NOT NULL,
    list_price_minor BIGINT       NOT NULL,
    discount_minor   BIGINT       NOT NULL,
    final_price_minor BIGINT      NOT NULL,
    tax_minor        BIGINT       NOT NULL,
    refunded         BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_items_instructor ON order_items (instructor_id);

CREATE TABLE coupon_redemptions
(
    id          UUID PRIMARY KEY,
    coupon_id   UUID        NOT NULL REFERENCES coupons (id),
    user_id     UUID        NOT NULL REFERENCES users (id),
    order_id    UUID        NOT NULL UNIQUE REFERENCES orders (id),
    redeemed_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_coupon_redemptions_coupon_user ON coupon_redemptions (coupon_id, user_id);

CREATE TABLE refunds
(
    id                 UUID PRIMARY KEY,
    order_id           UUID         NOT NULL REFERENCES orders (id),
    user_id            UUID         NOT NULL,
    amount_minor       BIGINT       NOT NULL CHECK (amount_minor > 0),
    item_ids           UUID[]       NOT NULL,
    reason             VARCHAR(500) NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    provider_refund_id VARCHAR(100) UNIQUE,
    decided_by         UUID,
    decision_note      VARCHAR(500),
    decided_at         TIMESTAMPTZ,
    processed_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    version            BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_refunds_status ON refunds (status, created_at);
CREATE INDEX idx_refunds_order ON refunds (order_id);
