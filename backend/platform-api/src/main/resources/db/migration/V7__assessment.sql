CREATE TABLE assessments
(
    id                     UUID PRIMARY KEY,
    course_id              UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    lesson_id              UUID REFERENCES lessons (id) ON DELETE SET NULL,
    title                  VARCHAR(200) NOT NULL,
    description            TEXT,
    type                   VARCHAR(20)  NOT NULL,
    pass_percent           INT          NOT NULL DEFAULT 70 CHECK (pass_percent BETWEEN 0 AND 100),
    time_limit_minutes     INT,
    max_attempts           INT          NOT NULL DEFAULT 3,
    required_for_completion BOOLEAN     NOT NULL DEFAULT TRUE,
    published              BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    version                BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_assessments_course ON assessments (course_id);

CREATE TABLE questions
(
    id            UUID PRIMARY KEY,
    assessment_id UUID        NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
    type          VARCHAR(20) NOT NULL,
    prompt        TEXT        NOT NULL,
    explanation   TEXT,
    points        INT         NOT NULL DEFAULT 1 CHECK (points > 0),
    position      INT         NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    version       BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_questions_assessment ON questions (assessment_id, position);

CREATE TABLE answer_options
(
    id          UUID PRIMARY KEY,
    question_id UUID         NOT NULL REFERENCES questions (id) ON DELETE CASCADE,
    text        VARCHAR(1000) NOT NULL,
    correct     BOOLEAN      NOT NULL DEFAULT FALSE,
    position    INT          NOT NULL
);
CREATE INDEX idx_answer_options_question ON answer_options (question_id, position);

CREATE TABLE submissions
(
    id            UUID PRIMARY KEY,
    assessment_id UUID        NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
    user_id       UUID        NOT NULL REFERENCES users (id),
    course_id     UUID        NOT NULL,
    attempt_no    INT         NOT NULL,
    answers       JSONB       NOT NULL,
    score         INT,
    max_score     INT,
    percent       INT,
    passed        BOOLEAN,
    status        VARCHAR(20) NOT NULL,
    feedback      TEXT,
    graded_by     UUID,
    submitted_at  TIMESTAMPTZ NOT NULL,
    graded_at     TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    version       BIGINT      NOT NULL DEFAULT 0,
    UNIQUE (assessment_id, user_id, attempt_no)
);
CREATE INDEX idx_submissions_user ON submissions (user_id, course_id);

CREATE TABLE certificates
(
    id              UUID PRIMARY KEY,
    serial          VARCHAR(32)  NOT NULL UNIQUE,
    user_id         UUID         NOT NULL REFERENCES users (id),
    course_id       UUID         NOT NULL REFERENCES courses (id),
    learner_name    VARCHAR(150) NOT NULL,
    course_title    VARCHAR(160) NOT NULL,
    instructor_name VARCHAR(150) NOT NULL,
    issued_at       TIMESTAMPTZ  NOT NULL,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    UNIQUE (user_id, course_id)
);
