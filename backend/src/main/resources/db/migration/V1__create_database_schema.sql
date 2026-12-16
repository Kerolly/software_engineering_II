-- Initial database schema for Kodeling.

-- Curriculum

CREATE TABLE languages (
                         id UUID PRIMARY KEY DEFAULT uuidv7(),
                         code TEXT NOT NULL UNIQUE,
                         name TEXT NOT NULL,
                         position INTEGER NOT NULL CHECK (position > 0),
                         enabled BOOLEAN NOT NULL DEFAULT FALSE,
                         archived_at TIMESTAMPTZ,

                         CONSTRAINT uq_languages_position
                           UNIQUE (position)
                             DEFERRABLE INITIALLY IMMEDIATE
);

CREATE TABLE stages (
                      id UUID PRIMARY KEY DEFAULT uuidv7(),
                      language_id UUID NOT NULL REFERENCES languages(id),
                      name TEXT NOT NULL,
                      position INTEGER NOT NULL CHECK (position > 0),
                      status TEXT NOT NULL DEFAULT 'DRAFT',

                      CONSTRAINT chk_stages_status
                        CHECK (status IN ('DRAFT', 'LIVE', 'ARCHIVED')),

                      CONSTRAINT uq_stages_position
                        UNIQUE (language_id, position)
                          DEFERRABLE INITIALLY IMMEDIATE
);

CREATE TABLE sectors (
                       id UUID PRIMARY KEY DEFAULT uuidv7(),
                       stage_id UUID NOT NULL REFERENCES stages(id),
                       name TEXT NOT NULL,
                       position INTEGER NOT NULL CHECK (position > 0),
                       archived_at TIMESTAMPTZ,

                       CONSTRAINT uq_sectors_position
                         UNIQUE (stage_id, position)
                           DEFERRABLE INITIALLY IMMEDIATE
);

-- Users

CREATE TABLE users (
                     id UUID PRIMARY KEY DEFAULT uuidv7(),
                     auth_subject TEXT NOT NULL UNIQUE,
                     email TEXT NOT NULL,
                     display_name TEXT NOT NULL,
                     role TEXT NOT NULL DEFAULT 'USER',
                     status TEXT NOT NULL DEFAULT 'ACTIVE',
                     blocked_reason TEXT,
                     blocked_note TEXT,
                     blocked_by UUID REFERENCES users(id),
                     blocked_at TIMESTAMPTZ,
                     must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
                     time_zone TEXT NOT NULL DEFAULT 'UTC',
                     time_zone_changed_at TIMESTAMPTZ,
                     xp INTEGER NOT NULL DEFAULT 0 CHECK (xp >= 0),
                     level INTEGER NOT NULL DEFAULT 1 CHECK (level >= 1),
                     created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                     CONSTRAINT chk_users_role
                       CHECK (role IN ('USER', 'ADMIN')),

                     CONSTRAINT chk_users_status
                       CHECK (status IN ('ACTIVE', 'BLOCKED')),

                     CONSTRAINT chk_users_blocking
                       CHECK (
                         (
                           status = 'BLOCKED'
                             AND blocked_reason IS NOT NULL
                             AND char_length(trim(blocked_reason)) BETWEEN 1 AND 500
                             AND blocked_reason ~ '[^[:space:]]'
                             AND blocked_by IS NOT NULL
                             AND blocked_at IS NOT NULL
                           )
                           OR
                         (
                           status = 'ACTIVE'
                             AND blocked_reason IS NULL
                             AND blocked_note IS NULL
                             AND blocked_by IS NULL
                             AND blocked_at IS NULL
                           )
                         )
);

-- Problems and content revisions

CREATE TABLE problems (
                        id UUID PRIMARY KEY DEFAULT uuidv7(),
                        sector_id UUID NOT NULL REFERENCES sectors(id),
                        slug TEXT UNIQUE,
                        position INTEGER NOT NULL CHECK (position > 0),
                        status TEXT NOT NULL DEFAULT 'DRAFT',
                        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                        CONSTRAINT chk_problems_status
                          CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),

                        CONSTRAINT chk_problems_slug
                          CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),

    CONSTRAINT chk_problems_published_slug
        CHECK (status <> 'PUBLISHED' OR slug IS NOT NULL),

    CONSTRAINT uq_problems_position
        UNIQUE (sector_id, position)
        DEFERRABLE INITIALLY IMMEDIATE
);

CREATE TABLE problem_revisions (
                                 id UUID PRIMARY KEY DEFAULT uuidv7(),
                                 problem_id UUID NOT NULL REFERENCES problems(id),
                                 revision_number INTEGER NOT NULL CHECK (revision_number > 0),
                                 status TEXT NOT NULL DEFAULT 'DRAFT',
                                 title TEXT,
                                 difficulty TEXT NOT NULL DEFAULT 'EASY',
                                 statement_markdown TEXT,
                                 parameter_signature TEXT,
                                 starter_code TEXT,
                                 reference_solution TEXT,
                                 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                 published_at TIMESTAMPTZ,

                                 CONSTRAINT chk_problem_revisions_status
                                   CHECK (status IN ('DRAFT', 'PUBLISHED', 'SUPERSEDED')),

                                 CONSTRAINT chk_problem_revisions_difficulty
                                   CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),

                                 CONSTRAINT uq_problem_revisions_number
                                   UNIQUE (problem_id, revision_number),

                                 CONSTRAINT uq_problem_revisions_identity
                                   UNIQUE (problem_id, id),

                                 CONSTRAINT chk_problem_revisions_published_at
                                   CHECK (
                                     (status = 'DRAFT' AND published_at IS NULL)
                                       OR
                                     (status IN ('PUBLISHED', 'SUPERSEDED')
                                       AND published_at IS NOT NULL)
                                     )
);

CREATE UNIQUE INDEX uq_problem_revisions_draft
  ON problem_revisions (problem_id)
  WHERE status = 'DRAFT';

CREATE UNIQUE INDEX uq_problem_revisions_published
  ON problem_revisions (problem_id)
  WHERE status = 'PUBLISHED';

CREATE TABLE test_cases (
                          id UUID PRIMARY KEY DEFAULT uuidv7(),
                          problem_revision_id UUID NOT NULL
                            REFERENCES problem_revisions(id),
                          position INTEGER NOT NULL CHECK (position > 0),
                          args JSONB,
                          expected JSONB,
                          description TEXT,

                          CONSTRAINT chk_test_cases_args
                            CHECK (jsonb_typeof(args) = 'array'),

                          CONSTRAINT uq_test_cases_position
                            UNIQUE (problem_revision_id, position)
                              DEFERRABLE INITIALLY IMMEDIATE,

                          CONSTRAINT uq_test_cases_identity
                            UNIQUE (problem_revision_id, id, position)
);

CREATE TABLE hints (
                     id UUID PRIMARY KEY DEFAULT uuidv7(),
                     problem_revision_id UUID NOT NULL
                       REFERENCES problem_revisions(id),
                     position INTEGER NOT NULL CHECK (position BETWEEN 1 AND 3),
                     text TEXT,

                     CONSTRAINT uq_hints_position
                       UNIQUE (problem_revision_id, position)
                         DEFERRABLE INITIALLY IMMEDIATE
);
CREATE TABLE tags (
                    id UUID PRIMARY KEY DEFAULT uuidv7(),
                    name TEXT NOT NULL UNIQUE,

                    CONSTRAINT chk_tags_name
                      CHECK (char_length(trim(name)) > 0)
);

CREATE TABLE problem_tags (
                            problem_revision_id UUID NOT NULL
                              REFERENCES problem_revisions(id),
                            tag_id UUID NOT NULL REFERENCES tags(id),

                            PRIMARY KEY (problem_revision_id, tag_id)
);

CREATE INDEX idx_problem_tags_tag_id
  ON problem_tags (tag_id);

-- Submissions and execution results

CREATE TABLE submissions (
                           id UUID PRIMARY KEY DEFAULT uuidv7(),
                           user_id UUID NOT NULL REFERENCES users(id),
                           problem_id UUID NOT NULL REFERENCES problems(id),
                           problem_revision_id UUID NOT NULL,
                           language TEXT NOT NULL REFERENCES languages(code),
                           code TEXT NOT NULL,
                           status TEXT NOT NULL DEFAULT 'PENDING',
                           tests_total INTEGER NOT NULL CHECK (tests_total > 0),
                           tests_passed INTEGER NOT NULL DEFAULT 0,
                           submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                           finished_at TIMESTAMPTZ,

                           CONSTRAINT fk_submissions_revision
                             FOREIGN KEY (problem_id, problem_revision_id)
                               REFERENCES problem_revisions(problem_id, id),

                           CONSTRAINT chk_submissions_status
                             CHECK (status IN (
                                               'PENDING',
                                               'RUNNING',
                                               'ACCEPTED',
                                               'WRONG_ANSWER',
                                               'RUNTIME_ERROR',
                                               'TIME_LIMIT_EXCEEDED',
                                               'COMPILE_ERROR',
                                               'INTERNAL_ERROR'
                               )),

                           CONSTRAINT chk_submissions_tests_passed
                             CHECK (tests_passed BETWEEN 0 AND tests_total),

                           CONSTRAINT chk_submissions_accepted
                             CHECK (
                               status <> 'ACCEPTED'
                                 OR tests_passed = tests_total
                               ),

                           CONSTRAINT chk_submissions_finished_at
                             CHECK (
                               (
                                 status IN ('PENDING', 'RUNNING')
                                   AND finished_at IS NULL
                                 )
                                 OR
                               (
                                 status NOT IN ('PENDING', 'RUNNING')
                                   AND finished_at IS NOT NULL
                                   AND finished_at >= submitted_at
                                 )
                               ),

                           CONSTRAINT uq_submissions_revision
                             UNIQUE (id, problem_revision_id),

                           CONSTRAINT uq_submissions_identity
                             UNIQUE (id, user_id, problem_id)
);

CREATE INDEX idx_submissions_user_submitted_at
  ON submissions (user_id, submitted_at);

CREATE INDEX idx_submissions_status_submitted_at
  ON submissions (status, submitted_at);

CREATE INDEX idx_submissions_user_problem_status
  ON submissions (user_id, problem_id, status);


CREATE TABLE test_results (
                            id UUID PRIMARY KEY DEFAULT uuidv7(),
                            submission_id UUID NOT NULL,
                            problem_revision_id UUID NOT NULL,
                            test_case_id UUID NOT NULL,
                            test_index INTEGER NOT NULL CHECK (test_index > 0),
                            status TEXT NOT NULL,
                            actual_output JSONB,
                            stdout TEXT,
                            error_type TEXT,
                            error_message TEXT,
                            error_line INTEGER CHECK (error_line > 0),
                            runtime_ms INTEGER CHECK (runtime_ms >= 0),

                            CONSTRAINT fk_test_results_submission
                              FOREIGN KEY (submission_id, problem_revision_id)
                                REFERENCES submissions(id, problem_revision_id),

                            CONSTRAINT fk_test_results_test_case
                              FOREIGN KEY (problem_revision_id, test_case_id, test_index)
                                REFERENCES test_cases(problem_revision_id, id, position),

                            CONSTRAINT chk_test_results_status
                              CHECK (status IN (
                                                'PASSED',
                                                'WRONG_ANSWER',
                                                'RUNTIME_ERROR',
                                                'TIME_LIMIT_EXCEEDED',
                                                'NOT_EXECUTED'
                                )),

                            CONSTRAINT uq_test_results_index
                              UNIQUE (submission_id, test_index),

                            CONSTRAINT uq_test_results_test_case
                              UNIQUE (submission_id, test_case_id)
);

-- Gamification

CREATE TABLE xp_events (
                         id UUID PRIMARY KEY DEFAULT uuidv7(),
                         user_id UUID NOT NULL REFERENCES users(id),
                         problem_id UUID NOT NULL REFERENCES problems(id),
                         submission_id UUID NOT NULL UNIQUE,
                         base_xp INTEGER NOT NULL CHECK (base_xp >= 0),
                         hints_used INTEGER NOT NULL CHECK (hints_used BETWEEN 0 AND 3),
                         xp_awarded INTEGER NOT NULL,
                         awarded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                         CONSTRAINT chk_xp_events_awarded
                           CHECK (xp_awarded BETWEEN 0 AND base_xp),

                         CONSTRAINT uq_xp_events_user_problem
                           UNIQUE (user_id, problem_id),

                         CONSTRAINT fk_xp_events_submission
                           FOREIGN KEY (submission_id, user_id, problem_id)
                             REFERENCES submissions(id, user_id, problem_id)
);

CREATE INDEX idx_xp_events_awarded_at
  ON xp_events (awarded_at);

CREATE TABLE user_streaks (
                            user_id UUID PRIMARY KEY REFERENCES users(id),
                            current_streak INTEGER NOT NULL DEFAULT 0
                              CHECK (current_streak >= 0),
                            longest_streak INTEGER NOT NULL DEFAULT 0,
                            last_active_day DATE,
                            freezes_available INTEGER NOT NULL DEFAULT 0
                              CHECK (freezes_available BETWEEN 0 AND 1),

                            CONSTRAINT chk_user_streaks_longest
                              CHECK (longest_streak >= current_streak)
);

CREATE TABLE activity_days (
                             user_id UUID NOT NULL REFERENCES users(id),
                             day DATE NOT NULL,
                             accepted_count INTEGER NOT NULL DEFAULT 0
                               CHECK (accepted_count >= 0),
                             freeze_used BOOLEAN NOT NULL DEFAULT FALSE,

                             PRIMARY KEY (user_id, day)
);

CREATE TABLE hint_reveals (
                            id UUID PRIMARY KEY DEFAULT uuidv7(),
                            user_id UUID NOT NULL REFERENCES users(id),
                            hint_id UUID NOT NULL REFERENCES hints(id),
                            revealed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                            CONSTRAINT uq_hint_reveals_user_hint
                              UNIQUE (user_id, hint_id)
);

CREATE TABLE badges (
                      id UUID PRIMARY KEY DEFAULT uuidv7(),
                      code TEXT NOT NULL UNIQUE,
                      name TEXT NOT NULL,
                      description TEXT NOT NULL,
                      rule_type TEXT NOT NULL,
                      threshold INTEGER NOT NULL CHECK (threshold > 0),
                      enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE user_badges (
                           user_id UUID NOT NULL REFERENCES users(id),
                           badge_id UUID NOT NULL REFERENCES badges(id),
                           awarded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                           PRIMARY KEY (user_id, badge_id)
);

CREATE TABLE user_stage_unlocks (
                                  user_id UUID NOT NULL REFERENCES users(id),
                                  stage_id UUID NOT NULL REFERENCES stages(id),
                                  unlocked_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                  PRIMARY KEY (user_id, stage_id)
);

-- Administration

CREATE TABLE app_settings (
                            key TEXT PRIMARY KEY,
                            value TEXT NOT NULL,
                            value_type TEXT NOT NULL,
                            min_value TEXT,
                            max_value TEXT,
                            updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                            updated_by UUID REFERENCES users(id)
);

CREATE TABLE admin_dry_runs (
                              id UUID PRIMARY KEY DEFAULT uuidv7(),
                              admin_id UUID NOT NULL REFERENCES users(id),
                              executed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_admin_dry_runs_admin_executed_at
  ON admin_dry_runs (admin_id, executed_at);


-- Initial reference data

INSERT INTO languages (code, name, position, enabled)
VALUES ('PYTHON', 'Python', 1, TRUE);
