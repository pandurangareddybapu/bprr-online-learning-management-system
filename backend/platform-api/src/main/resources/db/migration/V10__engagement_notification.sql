CREATE TABLE reviews
(
    id               UUID PRIMARY KEY,
    course_id        UUID        NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    user_id          UUID        NOT NULL REFERENCES users (id),
    rating           SMALLINT    NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment          VARCHAR(4000),
    status           VARCHAR(20) NOT NULL,
    instructor_reply VARCHAR(4000),
    replied_at       TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (course_id, user_id)
);
CREATE INDEX idx_reviews_course ON reviews (course_id, created_at DESC);

CREATE TABLE announcements
(
    id         UUID PRIMARY KEY,
    course_id  UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    author_id  UUID         NOT NULL REFERENCES users (id),
    title      VARCHAR(200) NOT NULL,
    body       TEXT         NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    version    BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_announcements_course ON announcements (course_id, created_at DESC);

CREATE TABLE notifications
(
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(50)  NOT NULL,
    title      VARCHAR(200) NOT NULL,
    body       VARCHAR(2000) NOT NULL,
    link       VARCHAR(500),
    dedupe_key VARCHAR(200) UNIQUE,
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

CREATE TABLE device_tokens
(
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token      VARCHAR(300) NOT NULL UNIQUE,
    platform   VARCHAR(10)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE notification_preferences
(
    user_id        UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    email_enabled  BOOLEAN     NOT NULL DEFAULT TRUE,
    push_enabled   BOOLEAN     NOT NULL DEFAULT TRUE,
    sms_enabled    BOOLEAN     NOT NULL DEFAULT FALSE,
    reminders_enabled BOOLEAN  NOT NULL DEFAULT TRUE,
    updated_at     TIMESTAMPTZ NOT NULL
);
