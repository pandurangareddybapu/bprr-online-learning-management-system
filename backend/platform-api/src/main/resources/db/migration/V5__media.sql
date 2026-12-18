CREATE TABLE media_assets
(
    id                UUID PRIMARY KEY,
    owner_id          UUID         NOT NULL REFERENCES users (id),
    course_id         UUID,
    kind              VARCHAR(20)  NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type      VARCHAR(120) NOT NULL,
    detected_type     VARCHAR(120),
    size_bytes        BIGINT       NOT NULL CHECK (size_bytes > 0),
    source_key        VARCHAR(500) NOT NULL,
    hls_master_key    VARCHAR(500),
    thumbnail_key     VARCHAR(500),
    duration_seconds  NUMERIC(10, 2),
    width             INT,
    height            INT,
    video_codec       VARCHAR(40),
    audio_codec       VARCHAR(40),
    failure_reason    TEXT,
    ready_at          TIMESTAMPTZ,
    deleted_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    version           BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_media_assets_owner ON media_assets (owner_id, created_at DESC);
CREATE INDEX idx_media_assets_course ON media_assets (course_id);

CREATE TABLE upload_sessions
(
    id             UUID PRIMARY KEY,
    asset_id       UUID         NOT NULL REFERENCES media_assets (id) ON DELETE CASCADE,
    owner_id       UUID         NOT NULL,
    storage_upload_id VARCHAR(500) NOT NULL,
    part_size      BIGINT       NOT NULL,
    total_parts    INT          NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    expires_at     TIMESTAMPTZ  NOT NULL,
    completed_at   TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_upload_sessions_status ON upload_sessions (status, expires_at);

CREATE TABLE video_processing_jobs
(
    id              UUID PRIMARY KEY,
    asset_id        UUID        NOT NULL REFERENCES media_assets (id) ON DELETE CASCADE,
    job_type        VARCHAR(30) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    attempts        INT         NOT NULL DEFAULT 0,
    max_attempts    INT         NOT NULL DEFAULT 3,
    next_attempt_at TIMESTAMPTZ,
    dispatched_at   TIMESTAMPTZ,
    started_at      TIMESTAMPTZ,
    finished_at     TIMESTAMPTZ,
    last_error_code VARCHAR(60),
    last_error      TEXT,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_vpj_status_next ON video_processing_jobs (status, next_attempt_at);
CREATE INDEX idx_vpj_asset ON video_processing_jobs (asset_id);

CREATE TABLE media_renditions
(
    id                 UUID PRIMARY KEY,
    asset_id           UUID        NOT NULL REFERENCES media_assets (id) ON DELETE CASCADE,
    name               VARCHAR(20) NOT NULL,
    width              INT         NOT NULL,
    height             INT         NOT NULL,
    video_bitrate_kbps INT         NOT NULL,
    audio_bitrate_kbps INT         NOT NULL,
    playlist_key       VARCHAR(500) NOT NULL,
    UNIQUE (asset_id, name)
);

CREATE TABLE subtitles
(
    id          UUID PRIMARY KEY,
    asset_id    UUID        NOT NULL REFERENCES media_assets (id) ON DELETE CASCADE,
    language    VARCHAR(16) NOT NULL,
    label       VARCHAR(60) NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    is_default  BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (asset_id, language)
);
