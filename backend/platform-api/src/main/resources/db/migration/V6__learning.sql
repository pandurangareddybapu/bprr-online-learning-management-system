CREATE TABLE enrollments
(
    id               UUID PRIMARY KEY,
    user_id          UUID        NOT NULL REFERENCES users (id),
    course_id        UUID        NOT NULL REFERENCES courses (id),
    source           VARCHAR(20) NOT NULL,
    source_ref       VARCHAR(100),
    status           VARCHAR(20) NOT NULL,
    progress_percent INT         NOT NULL DEFAULT 0,
    last_lesson_id   UUID,
    last_accessed_at TIMESTAMPTZ,
    completed_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (user_id, course_id)
);
CREATE INDEX idx_enrollments_course ON enrollments (course_id);

CREATE TABLE entitlements
(
    id          UUID PRIMARY KEY,
    user_id     UUID        NOT NULL REFERENCES users (id),
    course_id   UUID        NOT NULL REFERENCES courses (id),
    source      VARCHAR(20) NOT NULL,
    source_ref  VARCHAR(100) NOT NULL,
    valid_from  TIMESTAMPTZ NOT NULL,
    valid_until TIMESTAMPTZ,
    revoked_at  TIMESTAMPTZ,
    revoke_reason VARCHAR(200),
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (user_id, course_id, source, source_ref)
);
CREATE INDEX idx_entitlements_user_course ON entitlements (user_id, course_id) WHERE revoked_at IS NULL;

CREATE TABLE lesson_progress
(
    id               UUID PRIMARY KEY,
    user_id          UUID        NOT NULL REFERENCES users (id),
    course_id        UUID        NOT NULL REFERENCES courses (id),
    lesson_id        UUID        NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    position_seconds INT         NOT NULL DEFAULT 0,
    watched_seconds  INT         NOT NULL DEFAULT 0,
    completed        BOOLEAN     NOT NULL DEFAULT FALSE,
    completed_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (user_id, lesson_id)
);
CREATE INDEX idx_lesson_progress_user_course ON lesson_progress (user_id, course_id);

-- High-volume append-only table. Candidate for monthly range partitioning / ClickHouse offload once volume justifies it.
CREATE TABLE watch_events
(
    id               UUID PRIMARY KEY,
    user_id          UUID        NOT NULL,
    course_id        UUID        NOT NULL,
    lesson_id        UUID        NOT NULL,
    instructor_id    UUID        NOT NULL,
    session_id       VARCHAR(64) NOT NULL,
    event_type       VARCHAR(20) NOT NULL,
    position_seconds INT         NOT NULL,
    watched_seconds  INT         NOT NULL DEFAULT 0,
    occurred_at      TIMESTAMPTZ NOT NULL,
    received_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_watch_events_time ON watch_events (occurred_at);
CREATE INDEX idx_watch_events_course ON watch_events (course_id, occurred_at);

CREATE TABLE bookmarks
(
    id               UUID PRIMARY KEY,
    user_id          UUID        NOT NULL REFERENCES users (id),
    course_id        UUID        NOT NULL REFERENCES courses (id),
    lesson_id        UUID        NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    position_seconds INT         NOT NULL DEFAULT 0,
    note             VARCHAR(1000),
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_bookmarks_user_course ON bookmarks (user_id, course_id);

CREATE TABLE learning_paths
(
    id          UUID PRIMARY KEY,
    slug        VARCHAR(120) NOT NULL UNIQUE,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    published   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE learning_path_courses
(
    path_id   UUID NOT NULL REFERENCES learning_paths (id) ON DELETE CASCADE,
    course_id UUID NOT NULL REFERENCES courses (id),
    position  INT  NOT NULL,
    PRIMARY KEY (path_id, course_id)
);
