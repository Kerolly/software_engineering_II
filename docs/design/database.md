# The database

Flyway V1 creates 21 application tables on PostgreSQL 18. PostgreSQL generates UUID v7 identifiers by default, using `uuidv7()`. Columns use `snake_case`. Instants use `timestamptz`, and calendar days use `date`. Status and difficulty values are stored as checked text. Test arguments and expected values use `jsonb`.

V1 seeds the enabled Python language (`PYTHON`, position 1). The curriculum, problems, users, settings and badges start empty. The settings and badge defaults belong to the settings issue, and initial admins belong to the auth bootstrap.

## Curriculum, problem revisions and submissions

```mermaid
erDiagram
    LANGUAGES ||--o{ STAGES : has
    STAGES ||--o{ SECTORS : has
    SECTORS ||--o{ PROBLEMS : has
    PROBLEMS ||--o{ PROBLEM_REVISIONS : versions
    PROBLEM_REVISIONS ||--o{ TEST_CASES : defines
    PROBLEM_REVISIONS ||--o{ HINTS : defines
    PROBLEM_REVISIONS ||--o{ PROBLEM_TAGS : classifies
    TAGS ||--o{ PROBLEM_TAGS : labels
    USERS ||--o{ SUBMISSIONS : submits
    LANGUAGES ||--o{ SUBMISSIONS : runs
    PROBLEMS ||--o{ SUBMISSIONS : receives
    PROBLEM_REVISIONS ||--o{ SUBMISSIONS : evaluated
    PROBLEM_REVISIONS ||--o{ TEST_RESULTS : identifies
    SUBMISSIONS ||--o{ TEST_RESULTS : contains
    TEST_CASES ||--o{ TEST_RESULTS : checked
```

| Table | Columns and database rules |
| --- | --- |
| `languages` | `id` PK, unique `code`, `name`, positive unique `position`, `enabled` (default false), optional `archived_at`. |
| `stages` | `id` PK, `language_id` FK, `name`, positive `position`, `status` (`DRAFT` by default, `LIVE`, `ARCHIVED`). Position is unique per language. |
| `sectors` | `id` PK, `stage_id` FK, `name`, positive `position`, optional `archived_at`. Position is unique per stage. |
| `problems` | `id` PK, `sector_id` FK, unique optional `slug`, positive `position`, `status` (`DRAFT` by default, `PUBLISHED`, `ARCHIVED`), `created_at`, `updated_at`. Position is unique per sector. An assigned slug must be lowercase kebab-case. A published problem must have a slug. |
| `problem_revisions` | `id` PK, `problem_id` FK, positive `revision_number` unique per problem, `status`, optional `title`, `statement_markdown`, `parameter_signature`, `starter_code` and `reference_solution`, `difficulty` (`EASY` by default, `MEDIUM`, `HARD`), `created_at`, `updated_at`, optional `published_at`. Status and timestamp rules are described below. |
| `test_cases` | `id` PK, `problem_revision_id` FK, positive `position` unique per revision, optional `args`, `expected` and `description`. A supplied `args` must be a JSON array, including `[]` for no arguments. `expected` supports JSON values. |
| `hints` | `id` PK, `problem_revision_id` FK, `position` between 1 and 3, optional `text`. The unique revision and position pair enforces at most three hints per revision. |
| `tags` | `id` PK and unique `name` with a trimmed length greater than zero. |
| `problem_tags` | Composite PK and FKs `(problem_revision_id, tag_id)`. Draft tag edits stay with the draft revision. A separate index on `tag_id` supports reverse lookup. |
| `submissions` | `id` PK, `user_id` FK, `problem_id` FK, `problem_revision_id` paired with `problem_id` in an FK, `language` FK to `languages.code`, `code`, `status`, `tests_total`, `tests_passed` (default zero), `submitted_at` and optional `finished_at`. Total must be positive and passed must be between zero and total. Accepted submissions must pass every test. |
| `test_results` | `id` PK, `submission_id`, `problem_revision_id`, `test_case_id`, positive `test_index`, checked `status`, optional `actual_output`, `stdout`, `error_type`, `error_message`, `error_line` (positive if supplied) and `runtime_ms` (nonnegative if supplied). Uniqueness prevents recording the same index or test twice for a submission. |

All columns are required unless described as optional. Creation, submission and other recorded event timestamps default to the current transaction timestamp where the migration declares a default. Lifecycle timestamps such as `published_at`, `archived_at` and `finished_at` are written explicitly. `updated_at` defaults at insert and must be maintained on updates by the application.

### Revisions and publication

V5 adds `problem_draft_placements` for edits to a published problem's slug, sector and position.
The row is keyed by draft revision ID and stores the full proposed placement, including an optional
slug. Without this row the editor inherits the stable problem's placement. The learner catalog continues
to read `problems`. Publication must validate and promote the pending placement in the same transaction
as the revision change.

- The problem row is the stable identity for navigation, solves and XP. Editing published content creates or updates a separate `DRAFT` revision. Each problem can have at most one `DRAFT` and one current `PUBLISHED` revision, enforced by partial unique indexes on `problem_id`. Earlier published content becomes `SUPERSEDED`. `published_at` is absent on drafts and required in both published states.
- Publish in one transaction. Supersede the current revision before marking the verified draft as published because the partial unique indexes are checked immediately. Keep publication and the stable problem’s visibility state consistent. The DB checks each row’s allowed states and timestamps. The service owns transitions, immutability and the invariant that a visible problem has a current published revision.
- Drafts can omit content and test fields. Once supplied, JSON test values must be valid JSON. The service checks a complete statement and title, the ready-to-publish test and hint counts and descriptions, the starter code and the reference solution's grader result for the exact revision being published. The function name is always `solve`. `parameter_signature` is optional editor metadata. Learner responses expose the published content and visible tests, withhold reference solutions and disclose hint text through the reveal flow.
- Archive published curriculum and problems without deleting history. The migration uses PostgreSQL's default `NO ACTION` for foreign-key deletion rules. Historical rows keep their referenced parents. A revision rollback interface is outside v0.1.0.

### Historical execution

- The composite submission FK pins the problem and its evaluated revision together. Results reference the submission and the same revision, then reference a test and its position in that revision. This prevents attaching tests from other revisions or assigning the wrong historical test index.
- Preserve the content of published and superseded revisions in the service. In particular, do not edit the arguments, expected result or description in a revision used for grading. Those fields are read from the pinned test for historical responses. The service selects only a valid published revision for new learner submissions and validates that the language matches the curriculum and an enabled runner. The DB accepts a reference to any existing revision of the same problem.
- Submission states are `PENDING`, `RUNNING`, `ACCEPTED`, `WRONG_ANSWER`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `COMPILE_ERROR` and `INTERNAL_ERROR`. In-flight submissions have no finish time. A terminal submission must have a finish time at or after submission. Result states are `PASSED`, `WRONG_ANSWER`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED` and `NOT_EXECUTED`. The grader and submission service determine aggregate counts and persist results consistently. Size limits and safe presentation of untrusted output belong to those services and the UI.

## Users, progress and administration

Flyway V4 adds the nullable `submissions.reward` column (`jsonb`): what an accepted submission gave (XP, new rank, badges, streak, unlocks), written in the verdict transaction.

Flyway V2 adds the nullable `users.auth_not_before` column (`timestamptz`). A null value means
the user has no additional sign-in cutoff. Admin bootstrap and the initial password change
set the earliest permitted Firebase sign-in time. The API rejects a token whose `auth_time`
precedes this instant, including a refreshed token from the same older session. Firebase
reports whole seconds, so a fractional cutoff takes effect at the next whole second.

```mermaid
erDiagram
    USERS o|--o{ USERS : blocks
    USERS ||--o| USER_STREAKS : tracks
    USERS ||--o{ ACTIVITY_DAYS : records
    USERS ||--o{ XP_EVENTS : earns
    PROBLEMS ||--o{ XP_EVENTS : rewards
    SUBMISSIONS ||--o| XP_EVENTS : supports
    USERS ||--o{ HINT_REVEALS : reveals
    HINTS ||--o{ HINT_REVEALS : revealed
    USERS ||--o{ USER_BADGES : earns
    BADGES ||--o{ USER_BADGES : awards
    USERS ||--o{ USER_STAGE_UNLOCKS : unlocks
    STAGES ||--o{ USER_STAGE_UNLOCKS : unlocked
    USERS o|--o{ APP_SETTINGS : updates
    USERS ||--o{ ADMIN_DRY_RUNS : requests
```

The two diagrams cover all 21 application tables. Repeated entities link the diagrams. Flyway manages its separate schema history table.

| Table | Columns and database rules |
| --- | --- |
| `users` | `id` PK, unique `auth_subject`, `email`, `display_name`, `role` (`USER` by default or `ADMIN`), `status` (`ACTIVE` by default or `BLOCKED`), `blocked_reason`, `blocked_note`, `blocked_by` (self-FK), `blocked_at`, `must_change_password` (default false), `time_zone` (default `UTC`), optional `time_zone_changed_at`, `xp` (nonnegative, default zero), `level` (at least one, default one), `created_at`. Blocked users require an actor and a timestamp. The reason is optional. When supplied, it must be nonblank and the API accepts at most 500 characters. The note is optional. Active users must have all four blocking fields unset. |
| `xp_events` | `id` PK, `user_id` and `problem_id` FKs, unique `submission_id`, `base_xp` (nonnegative), `hints_used` (0–3), `xp_awarded` (0 through base XP), `awarded_at`. The composite FK `(submission_id, user_id, problem_id)` matches the awarding submission, and `(user_id, problem_id)` is unique across revisions. |
| `user_streaks` | `user_id` PK/FK, `current_streak` and `longest_streak` (both default zero), optional `last_active_day`, `freezes_available` (0–1, default zero). Longest must be at least current, which is nonnegative. |
| `activity_days` | `user_id` FK and `day` as the composite PK, nonnegative `accepted_count` (default zero) and `freeze_used` (default false). |
| `hint_reveals` | `id` PK, `user_id` FK, `hint_id` FK, `revealed_at`. The user and hint pair is unique. |
| `badges` | `id` PK, unique `code`, `name`, `description`, `rule_type`, positive `threshold` and `enabled` (default true). |
| `user_badges` | `user_id` and `badge_id` as PK and FKs, plus `awarded_at`. |
| `user_stage_unlocks` | `user_id` and `stage_id` as PK and FKs, plus `unlocked_at`. An existing row represents a permanent unlock. |
| `app_settings` | `key` PK, `value`, `value_type`, optional `min_value` and `max_value`, `updated_at`, optional `updated_by` FK. |
| `admin_dry_runs` | `id` PK, `admin_id` FK and `executed_at`. Rows record attempts used for persistent rate limiting. The index on `(admin_id, executed_at)` supports recent-attempt lookups. |

### Progress and moderation rules

- Award XP from an accepted first solve once per user and problem across all revisions. Repeated practice can add submissions without awarding more XP. At most `dailyXpCap` XP is awarded per local day; there is no daily limit on solved problems. The service handles eligibility, hint penalties as of the first solve, ordering of concurrent verdicts, and transactional updates to XP, streak, activity and badges. The database enforces award uniqueness and matching identities, while eligibility requires reading the submission status. A solve can be read from an accepted submission, including a solve that awards zero XP.
- Compute activity dates in the user's time zone. `xp_events.awarded_at` supports period-based leaderboard queries. The service calculates level and rank, evaluates badge and stage criteria, and preserves a recorded stage unlock when curriculum or thresholds change. Badge eligibility and hint rules across revisions are service concerns. The unique keys make repeated recording safe to detect.
- Blocking stores the current reason, optional note, actor and timestamp. Unblocking clears them. The service must verify the actor is an admin, check the last-admin and self-blocking rules, and restrict visibility of blocking details. The self-FK only verifies the actor exists.
- A dry run records an admin attempt without creating a learner submission or a progress event. Authorization, atomic rate-limit admission and retention belong to the service. `app_settings` retains the last writer and update time. The service validates setting types, ranges and keys. Full audit logging and cosmetics are outside the v0.1.0 schema.

## Indexes and database responsibilities

| Area | Support in V1 |
| --- | --- |
| Curriculum reorder | Unique position constraints on languages, stages, sectors and problems are deferrable and initially immediate. Defer the affected constraints, apply all position updates in one transaction, then return to immediate checks or commit. Test and hint positions have the same deferrable uniqueness within a revision. |
| Revision lookup | Unique `(problem_id, revision_number)`, composite identity key `(problem_id, id)`, and partial unique indexes `uq_problem_revisions_draft` and `uq_problem_revisions_published`. |
| Submission lookup | `idx_submissions_user_submitted_at (user_id, submitted_at)` for recent submissions, `idx_submissions_status_submitted_at (status, submitted_at)` for processing and cleanup, and `idx_submissions_user_problem_status (user_id, problem_id, status)` for solved and history queries. |
| Composite FK targets | `test_cases(problem_revision_id, id, position)`, `submissions(id, problem_revision_id)` and `submissions(id, user_id, problem_id)` are unique FK targets. The extra columns pin the relationship to the correct revision, test position or awarding identity. |
| Reverse and time-range lookups | `idx_problem_tags_tag_id (tag_id)`, `idx_xp_events_awarded_at (awarded_at)` and `idx_admin_dry_runs_admin_executed_at (admin_id, executed_at)`. |
| Future services | Validate publish completeness, test outcomes, legal state transitions, revision immutability, enabled and matching runners, access permissions, permanent unlock retention, XP eligibility, typed settings and dry-run admission. Maintain `updated_at` when changing mutable rows. |
