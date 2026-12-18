CREATE TABLE users
(
    id           UUID PRIMARY KEY,
    external_id  VARCHAR(100) NOT NULL UNIQUE, -- Keycloak subject
    email        VARCHAR(320) NOT NULL,
    display_name VARCHAR(150) NOT NULL,
    avatar_url   VARCHAR(500),
    phone        VARCHAR(32),
    locale       VARCHAR(16)  NOT NULL DEFAULT 'en-IN',
    time_zone    VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    status       VARCHAR(20)  NOT NULL,
    deleted_at   TIMESTAMPTZ,
    last_seen_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_users_email_active ON users (lower(email)) WHERE status <> 'DELETED';

CREATE TABLE roles
(
    code        VARCHAR(40) PRIMARY KEY,
    description VARCHAR(200) NOT NULL
);

CREATE TABLE permissions
(
    code        VARCHAR(60) PRIMARY KEY,
    description VARCHAR(200) NOT NULL
);

CREATE TABLE role_permissions
(
    role_code       VARCHAR(40) NOT NULL REFERENCES roles (code),
    permission_code VARCHAR(60) NOT NULL REFERENCES permissions (code),
    PRIMARY KEY (role_code, permission_code)
);

CREATE TABLE user_roles
(
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_code  VARCHAR(40) NOT NULL REFERENCES roles (code),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role_code)
);

CREATE TABLE learner_profiles
(
    user_id    UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    headline   VARCHAR(200),
    interests  TEXT[]      NOT NULL DEFAULT '{}',
    marketing_consent BOOLEAN NOT NULL DEFAULT FALSE,
    consent_updated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);

INSERT INTO roles (code, description) VALUES
    ('LEARNER', 'Learner: browse, purchase and consume courses'),
    ('INSTRUCTOR', 'Approved instructor: author and sell courses'),
    ('ADMIN', 'Platform administrator');

INSERT INTO permissions (code, description) VALUES
    ('course:moderate', 'Approve or reject submitted courses'),
    ('instructor:approve', 'Approve or reject instructor applications'),
    ('user:manage', 'Suspend, reinstate and manage users'),
    ('refund:approve', 'Approve or reject refunds'),
    ('commission:manage', 'Manage commission rules'),
    ('payout:manage', 'Run and reconcile instructor payouts'),
    ('catalog:manage', 'Manage categories, plans, coupons and promotions'),
    ('report:view', 'View platform analytics and reports'),
    ('audit:view', 'View audit logs');

INSERT INTO role_permissions (role_code, permission_code)
SELECT 'ADMIN', code FROM permissions;
