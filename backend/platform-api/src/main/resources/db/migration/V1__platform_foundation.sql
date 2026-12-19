-- Platform foundation: Spring Modulith event publication registry (transactional outbox) and governance.

CREATE TABLE event_publication
(
    id                     UUID                     NOT NULL PRIMARY KEY,
    listener_id            TEXT                     NOT NULL,
    event_type             TEXT                     NOT NULL,
    serialized_event       TEXT                     NOT NULL,
    publication_date       TIMESTAMP WITH TIME ZONE NOT NULL,
    completion_date        TIMESTAMP WITH TIME ZONE,
    status                 TEXT,
    completion_attempts    INT,
    last_resubmission_date TIMESTAMP WITH TIME ZONE
);
CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);

CREATE TABLE audit_logs
(
    id             UUID PRIMARY KEY,
    actor_id       UUID,
    action         VARCHAR(100) NOT NULL,
    resource_type  VARCHAR(60)  NOT NULL,
    resource_id    VARCHAR(100),
    details        TEXT,
    ip_address     VARCHAR(64),
    correlation_id VARCHAR(100),
    occurred_at    TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_audit_logs_resource ON audit_logs (resource_type, resource_id);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id, occurred_at DESC);
CREATE INDEX idx_audit_logs_time ON audit_logs (occurred_at DESC);

CREATE TABLE moderation_cases
(
    id            UUID PRIMARY KEY,
    resource_type VARCHAR(40)  NOT NULL,
    resource_id   UUID         NOT NULL,
    reason        VARCHAR(60)  NOT NULL,
    details       TEXT,
    status        VARCHAR(20)  NOT NULL,
    reported_by   UUID,
    resolution    TEXT,
    resolved_by   UUID,
    resolved_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_moderation_cases_status ON moderation_cases (status, created_at);
