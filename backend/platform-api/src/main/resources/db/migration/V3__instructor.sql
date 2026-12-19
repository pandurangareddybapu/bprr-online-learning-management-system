CREATE TABLE instructor_profiles
(
    id                     UUID PRIMARY KEY,
    user_id                UUID         NOT NULL UNIQUE REFERENCES users (id),
    display_name           VARCHAR(150) NOT NULL,
    headline               VARCHAR(200),
    bio                    TEXT,
    expertise              TEXT[]       NOT NULL DEFAULT '{}',
    website_url            VARCHAR(500),
    avatar_url             VARCHAR(500),
    status                 VARCHAR(20)  NOT NULL,
    rejection_reason       TEXT,
    kyc_status             VARCHAR(20)  NOT NULL DEFAULT 'NOT_STARTED',
    payout_method          VARCHAR(20),
    payout_account_ref     VARCHAR(120), -- tokenized reference at the payout provider, never raw bank data
    payout_account_masked  VARCHAR(40),
    gstin                  VARCHAR(15),
    approved_at            TIMESTAMPTZ,
    approved_by            UUID,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    version                BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_instructor_profiles_status ON instructor_profiles (status, created_at);
