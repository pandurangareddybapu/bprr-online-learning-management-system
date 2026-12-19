CREATE TABLE categories
(
    id         UUID PRIMARY KEY,
    slug       VARCHAR(80)  NOT NULL UNIQUE,
    name       VARCHAR(120) NOT NULL,
    parent_id  UUID REFERENCES categories (id),
    sort_order INT          NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    version    BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE courses
(
    id                     UUID PRIMARY KEY,
    instructor_id          UUID         NOT NULL REFERENCES users (id),
    category_id            UUID REFERENCES categories (id),
    slug                   VARCHAR(160) NOT NULL UNIQUE,
    title                  VARCHAR(160) NOT NULL,
    subtitle               VARCHAR(250),
    description            TEXT,
    language               VARCHAR(16)  NOT NULL DEFAULT 'en',
    level                  VARCHAR(20)  NOT NULL DEFAULT 'ALL_LEVELS',
    price_minor            BIGINT       NOT NULL DEFAULT 0 CHECK (price_minor >= 0),
    currency               VARCHAR(3)      NOT NULL DEFAULT 'INR',
    status                 VARCHAR(20)  NOT NULL,
    subscription_eligible  BOOLEAN      NOT NULL DEFAULT FALSE,
    thumbnail_asset_id     UUID,
    promo_asset_id         UUID,
    requirements           TEXT[]       NOT NULL DEFAULT '{}',
    outcomes               TEXT[]       NOT NULL DEFAULT '{}',
    rejection_reason       TEXT,
    submitted_at           TIMESTAMPTZ,
    published_at           TIMESTAMPTZ,
    published_version      INT          NOT NULL DEFAULT 0,
    rating_avg             NUMERIC(3, 2) NOT NULL DEFAULT 0,
    rating_count           INT          NOT NULL DEFAULT 0,
    enrollment_count       INT          NOT NULL DEFAULT 0,
    duration_seconds       INT          NOT NULL DEFAULT 0,
    search_vector          TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('simple', coalesce(title, '')), 'A') ||
        setweight(to_tsvector('simple', coalesce(subtitle, '')), 'B') ||
        setweight(to_tsvector('simple', coalesce(description, '')), 'C')) STORED,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    version                BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_courses_instructor ON courses (instructor_id);
CREATE INDEX idx_courses_status_published ON courses (status, published_at DESC);
CREATE INDEX idx_courses_category ON courses (category_id) WHERE status = 'PUBLISHED';
CREATE INDEX idx_courses_search ON courses USING gin (search_vector);

CREATE TABLE course_versions
(
    id           UUID PRIMARY KEY,
    course_id    UUID        NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    version_no   INT         NOT NULL,
    snapshot     JSONB       NOT NULL,
    published_at TIMESTAMPTZ NOT NULL,
    published_by UUID,
    UNIQUE (course_id, version_no)
);

CREATE TABLE course_sections
(
    id         UUID PRIMARY KEY,
    course_id  UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    title      VARCHAR(200) NOT NULL,
    position   INT          NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    version    BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_course_sections_course ON course_sections (course_id, position);

CREATE TABLE lessons
(
    id               UUID PRIMARY KEY,
    course_id        UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    section_id       UUID         NOT NULL REFERENCES course_sections (id) ON DELETE CASCADE,
    title            VARCHAR(200) NOT NULL,
    type             VARCHAR(20)  NOT NULL,
    position         INT          NOT NULL,
    is_preview       BOOLEAN      NOT NULL DEFAULT FALSE,
    media_asset_id   UUID,
    article_body     TEXT,
    duration_seconds INT          NOT NULL DEFAULT 0,
    status           VARCHAR(20)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_lessons_section ON lessons (section_id, position);
CREATE INDEX idx_lessons_course ON lessons (course_id);
CREATE UNIQUE INDEX ux_lessons_media_asset ON lessons (media_asset_id) WHERE media_asset_id IS NOT NULL;

CREATE TABLE course_assets
(
    id             UUID PRIMARY KEY,
    course_id      UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    lesson_id      UUID REFERENCES lessons (id) ON DELETE CASCADE,
    media_asset_id UUID         NOT NULL,
    title          VARCHAR(200) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_course_assets_course ON course_assets (course_id);

INSERT INTO categories (id, slug, name, sort_order, created_at, updated_at) VALUES
    ('01900000-0000-7000-8000-000000000001', 'development', 'Development', 1, now(), now()),
    ('01900000-0000-7000-8000-000000000002', 'business', 'Business', 2, now(), now()),
    ('01900000-0000-7000-8000-000000000003', 'design', 'Design', 3, now(), now()),
    ('01900000-0000-7000-8000-000000000004', 'data-science', 'Data Science', 4, now(), now()),
    ('01900000-0000-7000-8000-000000000005', 'marketing', 'Marketing', 5, now(), now()),
    ('01900000-0000-7000-8000-000000000006', 'personal-development', 'Personal Development', 6, now(), now());
