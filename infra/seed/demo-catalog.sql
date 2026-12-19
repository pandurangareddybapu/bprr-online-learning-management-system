-- Demo catalog for local development and UI smoke tests. Idempotent. Never run in production.
INSERT INTO users (id, external_id, email, display_name, status, created_at, updated_at)
VALUES ('01900000-0000-7000-8000-00000000d001', 'demo-instructor', 'instructor@lms.local', 'Asha Raman', 'ACTIVE', now(), now())
ON CONFLICT (id) DO NOTHING;
INSERT INTO user_roles (user_id, role_code) VALUES ('01900000-0000-7000-8000-00000000d001', 'INSTRUCTOR'), ('01900000-0000-7000-8000-00000000d001', 'LEARNER')
ON CONFLICT DO NOTHING;
INSERT INTO instructor_profiles (id, user_id, display_name, headline, bio, expertise, status, created_at, updated_at, approved_at)
VALUES ('01900000-0000-7000-8000-00000000d101', '01900000-0000-7000-8000-00000000d001', 'Asha Raman', 'Principal Engineer & educator',
        'Asha has built payment and streaming platforms for 15 years and has taught over 40,000 developers.', '{Java,Spring,Architecture}', 'APPROVED', now(), now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO courses (id, instructor_id, category_id, slug, title, subtitle, description, level, price_minor, status, subscription_eligible,
                     outcomes, requirements, published_at, published_version, rating_avg, rating_count, enrollment_count, duration_seconds, created_at, updated_at)
VALUES
 ('01900000-0000-7000-8000-00000000c001', '01900000-0000-7000-8000-00000000d001', '01900000-0000-7000-8000-000000000001', 'modern-java-25',
  'Modern Java 25 for Backend Engineers', 'Records, pattern matching, virtual threads and structured concurrency in production',
  'A practical, project-based course on the Java 25 LTS release. Build a production-style service step by step, learn the language features that matter, and understand how virtual threads change the way we write servers.',
  'INTERMEDIATE', 49900, 'PUBLISHED', true, '{"Use records and sealed types to model domains","Write scalable servers with virtual threads","Apply pattern matching for cleaner code"}',
  '{"Basic Java knowledge"}', now() - interval '20 days', 1, 4.7, 312, 2140, 1800, now(), now()),
 ('01900000-0000-7000-8000-00000000c002', '01900000-0000-7000-8000-00000000d001', '01900000-0000-7000-8000-000000000004', 'sql-for-analysts',
  'SQL for Data Analysts', 'From SELECT to window functions with PostgreSQL',
  'Learn SQL the way analysts use it every day: joins, aggregations, window functions and query performance, using real-world datasets and PostgreSQL.',
  'BEGINNER', 0, 'PUBLISHED', false, '{"Write analytical queries confidently","Use window functions","Read query plans"}', '{}', now() - interval '5 days', 1, 4.5, 88, 910, 1200, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO course_sections (id, course_id, title, position, created_at, updated_at) VALUES
 ('01900000-0000-7000-8000-00000000e001', '01900000-0000-7000-8000-00000000c001', 'Getting started', 0, now(), now()),
 ('01900000-0000-7000-8000-00000000e002', '01900000-0000-7000-8000-00000000c002', 'Foundations', 0, now(), now())
ON CONFLICT (id) DO NOTHING;
INSERT INTO lessons (id, course_id, section_id, title, type, position, is_preview, article_body, duration_seconds, status, created_at, updated_at) VALUES
 ('01900000-0000-7000-8000-00000000f001', '01900000-0000-7000-8000-00000000c001', '01900000-0000-7000-8000-00000000e001', 'Why Java 25?', 'ARTICLE', 0, true,
  'Java 25 is the current long-term support release. In this course we use it everywhere: locally, in CI and in production containers.', 600, 'READY', now(), now()),
 ('01900000-0000-7000-8000-00000000f002', '01900000-0000-7000-8000-00000000c001', '01900000-0000-7000-8000-00000000e001', 'Records and sealed types', 'ARTICLE', 1, false,
  'Records give you transparent carriers for immutable data...', 1200, 'READY', now(), now()),
 ('01900000-0000-7000-8000-00000000f003', '01900000-0000-7000-8000-00000000c002', '01900000-0000-7000-8000-00000000e002', 'Your first query', 'ARTICLE', 0, true,
  'SELECT is the heart of SQL...', 1200, 'READY', now(), now())
ON CONFLICT (id) DO NOTHING;
