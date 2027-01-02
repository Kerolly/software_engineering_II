# API conventions

Rules for the HTTP API, shared by backend and frontend. Every endpoint must follow them; the checks listed at the end enforce the ones that can be automated.

> **Status:** submissions are implemented; `backend/openapi.json` is the exact contract.

## Base path

- All application endpoints live under `/api/v1/...`.
- The prefix is configured in **one place** (a path prefix applied to the REST controllers), never repeated in each `@RequestMapping`.
- `/healthz` and `/v3/api-docs` stay at the root. The API docs are on only in local development and in the tests, never in production.
- There is no CORS configuration: the browser always talks to a single origin (Vite proxy in dev, a `/api/*` rewrite on the frontend host in production (the rule file depends on the chosen host).

## Resources and URLs

- Plural nouns in kebab-case: `/api/v1/problems`, `/api/v1/submissions`.
- The current user is `/api/v1/me`. There is no public `/users/{id}`.
- Administration lives under `/api/v1/admin/...` (see *Authentication and roles*).
- Problems are addressed by a unique **`slug`** (`/api/v1/problems/two-sum`). Submissions and users are addressed by **UUID**.

## Identifiers

- Internal IDs are **UUID v7** (time-ordered), everywhere an ID is exposed except for problem slugs.

## JSON

- Property names are `camelCase`.
- Timestamps are ISO-8601 in UTC, e.g. `2026-10-30T17:19:40Z`.
- Enums are `UPPER_SNAKE_CASE` strings, e.g. `"difficulty": "EASY"`.
- No envelope: a single resource is the response body itself. Lists use the page object below; errors use `ProblemDetail`.

## Errors

All errors are `ProblemDetail` (RFC 9457), produced by one global `@RestControllerAdvice`:

```json
{
  "type": "https://kodeling/errors/validation",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid",
  "errors": [{ "field": "title", "message": "must not be blank" }]
}
```

| Status | Meaning |
| --- | --- |
| `400` | Invalid request (validation, malformed body). There is no `422`. |
| `401` | Not authenticated |
| `403` | Authenticated, but not allowed |
| `404` | Resource does not exist |
| `409` | Conflict with the current state |
| `413` | The request body is larger than 256 KB (`RequestBodyLimitFilter`) |
| `429` | Too many requests; `Retry-After` says when to try again |
| `503` | Temporarily unavailable or busy; with `Retry-After` when known |

## HTTP semantics

- `POST` that creates a resource returns `201` with a `Location` header.
- `PATCH` for partial updates; `PUT` only when replacing the whole resource.
- `DELETE` returns `204`.
- Work that runs in the background returns `202 Accepted` with the id of the new resource; the client polls it.

## Admin curriculum

Language codes accept up to 32 Unicode code points. Each problem tag accepts up to 64.
These are API input limits on the indexed PostgreSQL text fields. Test arguments and expected values,
including nested values, accept numbers with up to 400 digits in ordinary decimal notation.
Count the leading zero for fractions and any zeroes implied by the exponent. Exclude the sign and decimal point.


The `admin-curriculum` operations manage languages, stages and sectors under `/api/v1/admin`.
Create languages at `POST /languages`, stages at `POST /languages/{languageId}/stages` and sectors at
`POST /stages/{stageId}/sectors` relative to that admin path. Creation appends after the last position,
including archived rows. A language starts disabled unless explicitly enabled. A stage starts in `DRAFT`.
The response contains the resource and its canonical admin URL in `Location`.

Use `PATCH` on the individual resource to change its name, a language's `enabled` flag or a stage's
`DRAFT`/`LIVE` status. Omitted fields keep their values. Empty updates, explicit nulls, unknown fields
and attempts to edit a language code, parent or position return `400`.

Use `PUT` on the creation path followed by `/order`, with `{"orderedIds": [...]}`. Supply every
unarchived sibling exactly once, including disabled languages and draft stages. Languages form one
group, stages form a group per language, and sectors form a group per stage. The IDs take the group's
existing unarchived positions in the supplied order. Archived rows keep their positions. Duplicate IDs
return `400`. A different membership returns `409`. Successful reorders return `204`.

`DELETE` on an individual resource archives it and returns `204`, including on a retry. Archiving
a parent hides its branch from the learner catalog. Descendants retain their own states, and historical
submissions retain their evaluated revisions and results. Editing an archived resource or writing under
an archived ancestor returns `409`. A missing resource or parent in the URL returns `404`.

### Reading the curriculum

`GET /api/v1/admin/curriculum` returns the complete tree in one consistent snapshot. The root has a
`languages` array. Each entry contains a `language` resource and a `stages` array. Each stage entry
contains a `stage` resource and its `sectors` array. Siblings are ordered by position. Empty groups,
disabled languages, draft stages and archived resources are included. The editor can prepare content in
a disabled language or draft stage. Archived branches are read-only destinations.

## Admin problem editor

All paths below are relative to `/api/v1/admin` and require the database `ADMIN` role.

| Method and path | Request and result |
| --- | --- |
| `POST /problems` | Create a draft. Only `sectorId` is required. Returns `201`, the editor resource and its UUID-based admin URL in `Location`. |
| `GET /problems/{id}` | Return the editor resource, preferring the pending draft. Reading an editor never creates a revision. Archived problems can be inspected. |
| `PATCH /problems/{id}` | Save a non-empty partial edit. Returns `200` with the saved draft. Repeated saves reuse its revision ID. |
| `GET /problems?status=DRAFT&page=0&size=20` | Return a page of editor summaries in descending problem ID order. Omit `status` for all problems. Maximum page size is 100. |
| `DELETE /problems/{id}` | Archive the stable problem, retaining its revisions, submissions and results. Returns `204`, including on a retry. |

The editor response has a `problem` summary (stable ID and status, `hasDraft`, selected revision ID and status,
title, slug, stage, sector, position and difficulty), plus `statementMarkdown`, `parameterSignature`,
`starterCode`, `referenceSolution`, `testCases`, `hints` and `tags`. The list returns summaries only.
For a published problem with pending edits the list shows its draft metadata and `status: "PUBLISHED"`.
It appears once in the unfiltered list and qualifies for both `DRAFT` and `PUBLISHED`. Archived rows qualify
only for `ARCHIVED` and the unfiltered list, even when they retain a draft.

Creation and partial editing use a flat request body. For example:

```json
{
  "title": "Sum of evens",
  "slug": "sum-of-evens",
  "difficulty": "EASY",
  "testCases": [{"args": [[2, 3]], "expected": 2, "description": "Mixed input"}],
  "hints": ["Check the remainder after division by two."]
}
```

Omitted fields keep their values on a PATCH. A nullable text field (including `slug`) can be cleared with
`null`. A supplied array replaces that collection. Tests and hints take their positions from array order,
starting at 1. Each test can omit `args`, `expected` or `description`. A missing expected result represents
unfinished input; explicit JSON `null` is a valid expected value. Hints contain Markdown strings or null
placeholders, up to three. Tags are distinct non-blank strings. Test arguments must be JSON arrays when supplied.
Drafts may have no tests, hints, statement or reference solution. Code is stored as text.

The sector determines the stage. An optional `stageId` must match it. A new problem or a move to a different
sector defaults to the end of that sector's canonical positions. Other edits keep the existing position.
A supplied position must be positive and a non-null slug must be lowercase kebab-case. Invalid fields and
mismatched stages return `400`. Missing resources return `404`. Archived branches, edits to archived
problems and conflicts with a canonical slug or slot return `409`.

The first edit of published content copies the revision, including tests, hints and tags. Pending slug,
sector and position changes are stored with that draft. Two unpublished proposals can target the same future
slot or slug. The publishing transaction rechecks availability before promoting a proposal.
The learner catalog always uses the canonical placement and current published revision.

### Grading and publishing

| ADMIN operation | Request | Success |
| --- | --- | --- |
| `POST /api/v1/admin/problems/{id}/dry-run` | JSON `{"code":"def solve(x): return x"}` runs the supplied code. JSON `{}` runs the selected revision's saved reference solution. | `200` with `requestId`, `outcome`, `compileError`, `runtime` and ordered per-test results (`index`, `status`, `actualOutput`, `stdout`, `error`, `runtimeMs`). |
| `POST /api/v1/admin/problems/{id}/publish` | No body. The backend grades the saved reference solution of the pending draft on every request. | `200` with the newly published editor resource. |

Dry run uses the editor's selected revision, pending sector's language and stored test positions. It accepts
unfinished editorial content once there is runnable code and at least one test with an argument array and
an expected JSON value (including explicit JSON null). The current runner supports `PYTHON` and entry point
`solve`. Each admitted evaluation records one `admin_dry_runs` attempt. No submission, test result or
progress event is written. Both routes share the per-admin minute allowance from `submissionsPerUserPerMinute`,
defaulting to five when the setting is absent.

Publishing requires a non-blank title, lowercase kebab-case slug, non-blank statement and reference solution,
3–50 valid tests with non-blank descriptions, and 1–3 non-blank hints. Every test must pass within the
500 ms reference-solution budget in the grader design. A previous report cannot authorize publication.
After grading, a short write transaction checks the draft identity, version, editor content, language and test
positions again. It checks the destination slug and sector slot, supersedes the former published revision,
promotes the evaluated draft and applies its pending placement atomically. Submissions and historical test
results keep their original revision and test IDs.

An editorial conflict returns `409`. Incomplete input includes `checks`; a failing reference solution includes
the admin-only `report`. Unsupported languages and stale drafts also return `409`. Invalid grader input
returns `400`. A malformed or mismatched grader response returns `502`, an unavailable grader returns
`503`, and a grading timeout returns `504`. The minute limit returns `429` with `Retry-After`.

The backend sends authenticated JSON to `GRADER_URL/grade` using `GRADER_SHARED_SECRET`. By default it
uses the local `GRADER_PORT` (8090). Set `GRADER_URL` to the grader's HTTPS origin for remote hosting.
The default deadline per attempt is 150 seconds, with a 180-second total budget and at most one retry
for connection failure or HTTP 429, 500, 502 or 503. A grading deadline expires without a retry.

## Lists, filtering, sorting

- Pagination: `?page=0&size=20`. The maximum `size` is **100**.
- Page response:

  ```json
  { "items": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }
  ```

- Filters are explicit query parameters (`?difficulty=EASY&tag=arrays&q=sum`).
- Sorting is one parameter, `sort=field,direction` (e.g. `sort=title,asc`). Only whitelisted fields can be sorted.

## Authentication and roles

- Requests carry `Authorization: Bearer <JWT>`. The backend validates the token as a standard OIDC/JWT, so it does not depend on one provider. The provider is Firebase Authentication (email and password; the frontend gets an ID token with the Firebase SDK and sends it to the API): the backend checks the signature, the issuer **and the audience** (`aud` = Firebase project id). Spring does not check the audience by default, so add a validator.
- Token checks (all of them): `alg` is RS256 and `kid` is one of Google's public keys; the signature is valid; `exp` is in the future and `iat` and `auth_time` are in the past (up to 30 seconds ahead is accepted, for a difference between the clocks); `aud` is the Firebase project id; `iss` is `https://securetoken.google.com/<projectId>`; `sub` is not empty.
- The `users` table has its own `id` (UUID v7) and a unique **`authSubject`** column holding the token's `sub`.
- **RBAC** with two roles, `USER` and `ADMIN`, stored in our database, not in the auth provider.
- Routes under `/api/v1/admin/**` require `ADMIN`.
- The backend reads the user's status from its own database on every request. A `BLOCKED` user gets `403`, even with a valid token.
- The first admins have `must_change_password = true`. Until they change it, every endpoint except `POST /api/v1/me/password` answers `403` with `type` `https://kodeling/errors/password-change-required`. The flag is cleared only by that endpoint, never by a client call that says "I changed it" (*proposed*).
- XP and streaks are awarded only from verdicts computed by the server.
- `users.email` is unverified profile data and must never be used
  as proof of email ownership, for identity matching or authorization.
  Users are identified by their internal ID or Firebase `auth_subject`.

## DTOs

Controllers never return JPA entities, only DTOs (Java records). Mapping is manual at first.

## Backend layout

Packages are organized by feature under `com.ttvz.kodeling` (`system/`, `problems/`, `submissions/`, `users/`), alongside shared cross-cutting packages (`config/`, `common/`), each feature having its own controller, service, repository and DTOs, not by technical layer.
## OpenAPI and the generated client

- Every operation has a unique **`operationId`** in `verbNoun` camelCase (`listProblems`, `getProblem`, `createSubmission`, `getMe`). Orval names the generated functions after it. Do not rely on the names generated from method names.
- Every operation has one tag, the feature name (`problems`, `submissions`), so Orval groups the client by feature.
- The OpenAPI snapshot is committed as **`backend/openapi.json`**. Orval reads it from there.
- `just gen-api` regenerates `backend/openapi.json`: it starts PostgreSQL and runs the snapshot test in "write" mode (`-Dopenapi.write=true`), then runs Orval to regenerate the frontend client in `frontend/src/api/generated/` (committed too). Run it after **every** API change.
- The same snapshot test, run normally by `just test`, fails when the code and `backend/openapi.json` differ.
- A second automated test reads the spec and fails if an operation has no tag, a non-unique `operationId` or one that is not `verbNoun` camelCase.

## Code execution

- The server decides the verdict. The browser may run the tests for instant feedback ("Run", Pyodide), but only the server's verdict awards XP or streaks. A submission carries the **source code**, never a result computed by the client.
- The backend talks to the code runner through an internal interface (`Grader`), so the implementation can change without touching the public API. The proposed implementation is a separate Deno + Pyodide service (see [design/code-execution.md](design/code-execution.md)); it is pending the security review.
- There are no hidden tests for now: for every test the user must see **where** it failed and **why**. A flag for hidden tests can be added later, because results are already per test.

## Example (illustrative, not binding)

A hypothetical problem, "Two Sum".

**List**

```http
GET /api/v1/problems?difficulty=EASY&tag=arrays&page=0&size=20&sort=title,asc
```
```json
{
  "items": [
    { "slug": "two-sum", "title": "Two Sum", "difficulty": "EASY", "tags": ["arrays", "hash-table"] }
  ],
  "page": 0, "size": 20, "totalItems": 1, "totalPages": 1
}
```

**One problem, with all its tests**

```http
GET /api/v1/problems/two-sum
```
```json
{
  "slug": "two-sum",
  "title": "Two Sum",
  "difficulty": "EASY",
  "tags": ["arrays", "hash-table"],
  "statementMarkdown": "Given an array of integers `nums` and an integer `target`, ...",
  "starterCode": { "PYTHON": "def two_sum(nums, target):\n    pass\n" },
  "testCases": [
    { "index": 1, "input": { "nums": [2, 7, 11, 15], "target": 9 }, "expectedOutput": [0, 1] },
    { "index": 2, "input": { "nums": [3, 2, 4], "target": 6 }, "expectedOutput": [1, 2] }
  ]
}
```

**Submit**

```http
POST /api/v1/submissions
{ "problemSlug": "two-sum", "language": "PYTHON", "code": "def two_sum(nums, target):\n    ..." }
```
```http
202 Accepted
Location: /api/v1/submissions/0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44
{ "id": "0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44", "status": "PENDING" }
```

**Result.** The client polls until the status leaves `PENDING`/`RUNNING`. All tests are run, and each result says where and why it failed:

```http
GET /api/v1/submissions/0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44
```
```json
{
  "id": "0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44",
  "problemSlug": "two-sum",
  "language": "PYTHON",
  "status": "WRONG_ANSWER",
  "submittedAt": "2026-10-30T17:19:40Z",
  "summary": { "total": 40, "passed": 39, "failed": 1 },
  "results": [
    { "index": 1, "status": "PASSED", "runtimeMs": 8 },
    {
      "index": 25,
      "status": "WRONG_ANSWER",
      "input": { "nums": [3, 3], "target": 6 },
      "expectedOutput": [0, 1],
      "actualOutput": [1, 0],
      "stdout": "checking pair (3, 3)\n",
      "error": null,
      "runtimeMs": 9
    }
  ]
}
```

A test that crashes has `"status": "RUNTIME_ERROR"`, `"actualOutput": null` and `"error": { "type": "IndexError", "message": "list index out of range", "line": 4 }`, where `line` refers to the user's code, never to server internals.

- Per-test statuses: `PASSED`, `WRONG_ANSWER`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `NOT_EXECUTED`. A memory limit is a `RUNTIME_ERROR` with `"error": { "type": "MemoryLimitExceeded", ... }`, not a separate status.
- Submission statuses: `PENDING`, `RUNNING`, `ACCEPTED`, `WRONG_ANSWER`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `COMPILE_ERROR`, `INTERNAL_ERROR`.
- All tests run, within an overall time limit; tests not reached when the limit hits are reported with the status `NOT_EXECUTED`.
- The submission status is `ACCEPTED` when every test passed; otherwise it is the status of the first test that was executed and did not pass.

**Error**

```http
GET /api/v1/problems/nope  →  404
{ "type": "https://kodeling/errors/not-found", "title": "Problem not found", "status": 404, "detail": "No problem with slug 'nope'." }
```

**Current user and administration**

```http
GET /api/v1/me
{ "id": "0192f3a4-...", "displayName": "andrei", "role": "USER", "xp": 120, "level": 2, "streakDays": 5 }

POST /api/v1/admin/problems     (ADMIN only)  →  201, Location: /api/v1/problems/two-sum
```

**Admin user status and role**

These operations require an active administrator and use the local user UUID.

| Endpoint | Request | Success |
| --- | --- | --- |
| `POST /api/v1/admin/users/{id}/block` | Optional JSON object with optional nullable string `reason` | `204` |
| `POST /api/v1/admin/users/{id}/unblock` | No body | `204` |
| `PATCH /api/v1/admin/users/{id}/role` (`updateUserRole`) | Required JSON object with `"role":"ADMIN"` or `"role":"USER"` | `204` |

Role changes update only the local role. Repeating the current role succeeds. The existing bearer token sees the change on its next protected request. Promotion is allowed for unverified and blocked accounts; a blocked account remains blocked. A missing, null or unknown role returns `400`. Demoting the last active administrator or any administrator listed in `ADMIN_BOOTSTRAP_EMAILS` returns `409`. Self-demotion follows these same rules. Role and status changes share a transaction-level lock and recheck the caller after acquiring it.

Omitting the block body, sending `{}`, or sending `{"reason":null}` stores a null reason. A supplied reason must contain non-whitespace text and have at most 500 Unicode code points. Invalid input returns `400`. Blocking records the authenticated administrator and server timestamp. Repeating a block preserves the original metadata. Unblock clears the reason, note, actor and timestamp and can be repeated. Unknown users return `404`. Blocking yourself, blocking an administrator listed in `ADMIN_BOOTSTRAP_EMAILS`, or removing the last active administrator returns `409`. Authentication and access failures use the standard `401` and `403` responses.

**Other endpoints from the backend design** (*proposed*, to be confirmed with `admin-panel.md`)

```http
PATCH /api/v1/me                                   { "timeZone": "Europe/Bucharest" }   →  200
POST  /api/v1/me/password                          { "newPassword": "..." }             →  204 (only while must_change_password is true)
POST  /api/v1/problems/{slug}/hints/{position}/reveal                                   →  200 { "position": 2, "text": "...", "xpIfSolved": 5 }
GET   /api/v1/me/progress                                                               →  200 (XP, rank, streak, badges, activity)
POST  /api/v1/admin/problems/{id}/dry-run          { "code": "..." }                    →  200 (nothing stored, no XP)
POST  /api/v1/admin/problems/{id}/publish                                               →  200, or 409 with the failing tests
```

- The first change of the time zone from the default `UTC` does not start the 7-day limit.
- The problem detail returns only the number of hints; the text comes from the reveal endpoint, which records the reveal before it answers.

## Open points

- Rate limiting: `POST /api/v1/submissions` allows one submission in flight per user (`429`), `submissionsPerUserPerMinute` from the settings (`429`) and five in flight for all users (`503`), each with `Retry-After`. The daily and per-IP limits and the admin dry run of [design/submission-verification.md](design/submission-verification.md#5-rate-limiting-proposal) are not implemented yet.
- The auth provider.
- Which implementation sits behind `Grader`, and the Python-in-the-browser library used for instant feedback.
