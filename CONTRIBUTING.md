# Contributing

Shared working rules for team TTVZ. Every task, branch, commit and pull request follows the same structure, so the task list and the Git history always match.

To set up your machine, see [Running locally](README.md#running-locally) (`just setup`).

## Workflow

1. Pick an issue and assign it to yourself. Note its number, e.g. `58` (`#58`). Move its card to *In Progress* on the project board, if the team uses one.
2. Create a branch from an up-to-date `main`: `git switch main && git pull && git switch -c feat/58-login-with-firebase`.
3. Work in small steps and commit often.
4. Push the branch and open a pull request. The template is filled in for you.
5. Get at least one approval from a teammate. Fix review comments with new commits.
6. Merge the pull request. The branch is deleted after the merge. The issue closes by itself when the pull request says `Closes #<nr>`.

Never push directly to `main`. One pull request maps to one issue; keep it small and focused.

## Issues

Jira is no longer used. Tasks are **GitHub issues** of this repository. The number of the issue (`#58`) is the code of the task: it goes in the branch name and in the pull request title. The numbers are shared with pull requests, so an issue number is never the number of a pull request.

The old Jira codes (`SCRUM-58`) stay valid in the history, in the documents and in old branches, and the CI check still accepts them. New work uses the issue number.

- **Issue title:** `[TTVZ][Area] Description`, e.g. `[TTVZ][Auth] Implement login with Firebase`.
- **Issue body:** use the template (What, Steps, Depends on, Done when, Docs and design). Keep it short and without code: say what must be done, not how.
- **Labels:** always `ttvz` + one type label:
  `backend`, `frontend`, `devsecops` or `docs`.
- **Task** is internal technical work. **Story** is user-visible functionality ("As a user, I want… so that…").
- `[TTVZ]` and `[Area]` are used **only** in issue titles, never in branches, commits or pull requests.
- **A security problem that is still open and serious (critical or high) is never a public issue.** Send it as a private report: see [SECURITY.md](SECURITY.md).
- Every pull request starts from an issue. If there is none, create one first, even for a small change: the number is what links the branch, the pull request and the task.

## Branches

Format: `type/<nr>-short-description`, where `<nr>` is the issue number. Lowercase, words separated by hyphens.

```text
feat/58-login-with-firebase
fix/61-streak-timezone
docs/8-contributing-guide
```

## Commits

Format: `type(scope): description`. Lowercase, imperative mood, no trailing period. The scope is the part of the project the commit touches, in one lowercase word: for example `auth`, `problems`, `execution`, `gamification`, `setup`, `docs`, `ci`, `deps`.

```text
feat(auth): add login button to navbar
fix(gamification): reset streak at local midnight
docs(contributing): describe the branch naming rules
```

Types: `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.

Mark a breaking change with `!` after the type, e.g. `feat(api)!: change submission response format`.

Keep commits small and clear, so the reviewer can follow the change.

## Pull requests

Title format: `#<nr> Description`, e.g. `#58 Implement login with Firebase`. Write `Closes #<nr>` in the description (the template has the line), so the issue closes when the pull request is merged.

The title must contain the issue number. Write it clearly; it is what the team sees in the list of pull requests.

- Fill in the template: what changed, why, how to test.
- At least one approval is required before merging.
- Anything that touches code execution or the grader needs a security-minded review. Flag the risks in the description.

## CI checks

CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs on every pull request and on every push to `main`. `main` is protected: the **CI** check must pass and a teammate must approve before the merge.

### Run the same checks locally

Before you push, run:

```bash
just lint
just test
```

| CI job | What CI runs | Run it locally |
| --- | --- | --- |
| Backend | `./mvnw -B verify` against PostgreSQL 18 | `just test-backend` (starts PostgreSQL; `verify` in CI also packages the app) |
| Frontend | `npm ci`, `npm run lint`, `npm test`, `npm run build` | `just lint`, `just test-frontend`, then `npm run build` in `frontend/` |
| Conventions | The pull request title and the branch name | Compare them with [Branches](#branches) and [Pull requests](#pull-requests) |

When you change frontend code, also run `npm run build` in `frontend/`. It is the only check that runs the TypeScript compiler (`tsc -b`); the linter and the tests do not.

### Which jobs run on a pull request

The **Changes** job reads the files that the pull request changes ([.github/scripts/changed-parts.sh](.github/scripts/changed-parts.sh)), and **Backend**, **Frontend** and **Grader** run only when their part changed. **Conventions** and the final **CI** check always run, and a skipped job counts as passed. On `main` every job runs after each merge.

| The pull request changes | Backend | Frontend | Grader | CodeQL |
| --- | --- | --- | --- | --- |
| Only `docs/`, Markdown files at the root, `.github/ISSUE_TEMPLATE/`, the PR template, `.github/dependabot.yml`, `.env.example`, `docker-compose.yml`, `justfile`, `.gitignore`, `scripts/setup.*` | skipped | skipped | skipped | skipped |
| `backend/` | runs | | | runs |
| `frontend/`, `firebase.json`, `scripts/firebase-auth-smoke.mjs` | | runs | | runs |
| `backend/openapi.json` (the frontend generates its API client from it) | runs | runs | | runs |
| `grader/` | | | runs | runs |
| Anything else: `.github/workflows/`, the script itself, `.gitattributes`, a new file | runs | runs | runs | runs |

A path that is not in the table runs everything, so a new file that a build reads is checked until it is added to the script. If you add such a file, add it to `changed-parts.sh` and to this table in the same pull request.

### When CI is red

1. Open the failed check from the pull request (**Details**) or from the **Checks** tab. The **CI** check only collects the results of the other jobs, and its log lists them. Read the job with the red ✗: **Backend**, **Frontend** or **Conventions**.
2. Open the step with the red ✗ and read its log from the bottom up:
   - **Backend:** `Tests run: …, Failures: …` with the name of the failed test, or `COMPILATION ERROR` with the file and the line.
   - **Frontend:** oxlint prints the file, the line and the rule; Vitest marks the failed test with `FAIL`; the build prints TypeScript errors as `error TS…`. If `npm ci` fails because `package-lock.json` does not match `package.json`, run `npm install` in `frontend/` and commit the updated `package-lock.json`.
   - **Conventions:** the error line says what was expected and what it got.
3. When the backend job fails, the run also has a **backend-test-reports** artifact at the bottom of its **Summary** page, kept for 7 days. It holds the full report of each test class; open the `.txt` file of the failed one.
4. Reproduce the failure locally with the command from the table, fix it and push. CI runs again on the new commit and cancels the older run.
5. **Cancelled** usually means that a newer push replaced the run. If a job *exceeded the maximum execution time* (`timeout-minutes` in `ci.yml`), look for a test or a step that hangs. If GitHub itself failed (a download, a runner), use **Re-run failed jobs** on the run page.
6. **Re-run does not pick up a new pull request title:** it reuses the title the run started with. After fixing the title, push a new commit, or close and reopen the pull request. A wrong branch name needs a correctly named branch and a new pull request.

### Update a pinned action

Every action in `.github/workflows/` is pinned to a full commit SHA, with its version in a comment. Dependabot updates them once a month: it changes the SHA and the version comment together, in one `ci(deps): …` pull request for all the actions (see [Dependency updates (Dependabot)](#dependency-updates-dependabot)). Update an action by hand only when it publishes a security advisory before Dependabot's next run:

1. Read the release notes of the new version on the action's **Releases** page.
2. Find the commit of the new tag, for example:

   ```bash
   git ls-remote --tags https://github.com/github/codeql-action 'refs/tags/v4.39.5*'
   ```

   An annotated tag prints two lines. Use the SHA of the line that ends in `^{}`: it is the commit. The other SHA is the tag object.
3. Replace the SHA in every `uses:` line of that action, and update the version in the comment (`# v4.39.5`). The `init` and `analyze` steps of CodeQL always use the same SHA.
4. Open a pull request with a `ci(deps): …` commit. CI and CodeQL must be green before the merge.

## Code rules

- Never commit `.env`, passwords, API keys or tokens. Configuration goes through environment variables, each with an entry in `.env.example`.
- Files use LF line endings (enforced by `.gitattributes`).
- Run `just lint` and `just test` before opening a pull request (see [CI checks](#ci-checks)).
- API changes follow `docs/api-conventions.md`.
- Code, comments, commits, pull requests and docs are written in English.

## Code scanning (CodeQL)

CodeQL ([.github/workflows/codeql.yml](.github/workflows/codeql.yml)) looks for security bugs in the backend (Java), the frontend and the grader (TypeScript) and the GitHub Actions workflows. It runs on every push to `main` and every Monday on `main`, so new CodeQL rules also check code that has not changed, and on every pull request that changes code or workflows (see [Which jobs run on a pull request](#which-jobs-run-on-a-pull-request); on a documentation-only pull request **Analyze** is skipped). It can also be started by hand: **Actions** → **CodeQL** → **Run workflow**. The alerts are in the **Security and quality** tab, under **Code scanning**.

- **No CodeQL check is required to merge.** Only **CI** is required. If a CodeQL check is ever made required in the branch protection rule, a documentation-only pull request would wait for it forever: the skipped job reports one check named `Analyze (${{ matrix.language }})`, not one per language, and **Code scanning results / CodeQL** does not report at all. Before making one required, change `codeql.yml` so that the analysis runs on every pull request again, or skip its steps instead of the whole job.

- **Keep the default setup off.** CodeQL runs from this workflow (the *advanced setup*). If the *default setup* of code scanning is turned on in the repository settings, GitHub rejects the results of the workflow. To check: **Settings** → **Advanced Security** → **CodeQL analysis**. If it offers **Switch to advanced**, the default setup is on.
- **Java is analyzed without a build** (`build-mode: none`), so the workflow needs no JDK 25. This is less complete than a build: code generated during the build is not analyzed, and GitHub rates the accuracy of this mode *good*, against *best* for a manual build. If the backend starts generating code or grows a lot, switch Java to `build-mode: manual` with a JDK 25 build step.

### Read an alert

- On a pull request, CodeQL reports only the alerts on lines that the pull request changes. Each one is an annotation on its line in **Files changed**, and the **Code scanning results / CodeQL** check fails when an alert is critical or high, or an error.
- To list the alerts of one pull request in **Code scanning**, filter with `is:open pr:<number>`, for example `is:open pr:58`.
- Open the alert, from the annotation or from **Code scanning**. It shows:
  - the rule and its **Rule ID** (for example `js/xss`), the severity and the CWE;
  - the line, and for data-flow rules **Show paths**: how untrusted data (the *source*, for example a request parameter or the URL) reaches a dangerous call (the *sink*, for example an SQL query or `innerHTML`);
  - the rule's help (**Show more**): what the problem is and how to fix it, with examples.

### Handle an alert

1. **Check whether it is real.** Can untrusted data actually reach this code? Does something on the path already make it safe, such as validation, escaping or a parameterized query?
2. **Real:** fix it in the same pull request. For an alert on `main`, create an issue `[TTVZ][Security] …` with the link to the alert, and fix it in a `fix(security): …` pull request. The issue is public and the alert is not, so for a critical or high alert send a private report instead (see [SECURITY.md](SECURITY.md)). The alert closes by itself when the next analysis no longer finds it.
3. **Not real:** use **Dismiss alert**, pick the closest reason (*False positive*, *Used in tests* or *Won't fix*) and write in the comment why. The comment is all the next reader has, so "not relevant" is not enough.
4. **Not sure:** ask in the pull request and mention the DevSecOps teammate.

Do not merge with an open critical or high alert, and do not dismiss an alert only to turn the check green.

| Severity | What to do |
| --- | --- |
| Critical, High | Fix it before merging |
| Medium | Fix it before merging, or create an issue and link it in the pull request |
| Low, Warning, Note | Fix it if it is cheap, otherwise dismiss it with a reason |

## Dependency updates (Dependabot)

Dependabot ([.github/dependabot.yml](.github/dependabot.yml)) opens pull requests that update the dependencies of the backend (Maven), the frontend (npm) and the GitHub Actions workflows. Its alerts are in the **Security and quality** tab, under **Dependabot**.

| Kind | When | What you get |
| --- | --- | --- |
| Version update | Once a month (and a first run as soon as the configuration is on `main`) | One pull request per part with all its minor and patch updates, and one pull request for each major update |
| Security update | As soon as an advisory affects a dependency we use, whatever the schedule | One pull request per part with every available fix, linked to its alert |

A new version is proposed only after it has been public for 7 days (`cooldown`), so a compromised release is usually found and removed before it reaches us. Security updates are not delayed.

Alerts and security updates are turned on by the repository owner: **Settings** → **Advanced Security** → **Dependabot alerts** and **Dependabot security updates**. Version updates only need the configuration file.

### Its pull requests do not follow our naming

- The title is `build(deps): bump …` or `ci(deps): bump …`, and the branch starts with `dependabot/`. The **Conventions** job skips Dependabot's pull requests, and they need no issue.
- Merge them like any other pull request and keep the title: it becomes the commit message on `main`.
- Workflows that run on Dependabot's pull requests get a read-only token and no Actions secrets. CI needs neither; keep it that way, or every Dependabot pull request fails.

### Pull requests of other bots (ImgBot)

ImgBot opens pull requests that optimize the images of the repository. Like Dependabot's, they cannot follow our naming (the title is `[ImgBot] Optimize images`, the branch is `imgbot`), so the **Conventions** job skips them. The list of skipped authors is in the `conventions` job of [ci.yml](.github/workflows/ci.yml). Only pull requests **opened by the bot itself** are skipped; a teammate's pull request always follows the rules. To skip another bot, add its login (it ends in `[bot]`) to that list in a pull request of its own.

Review an ImgBot pull request like any other: only images should change (and SVG files are rewritten, so open the favicon), CI must be green, one approval, then merge.

### Review a Dependabot pull request

1. Read the description. Dependabot copies the release notes and the changelog of each updated package; for a major update, look for the breaking changes.
2. **CI** and **CodeQL** must be green. They are the real test of an update: the backend tests, the frontend tests and `npm run build` (the TypeScript check).
3. For a major update, or when CI is red, check out the branch and run `just lint`, `just test` and `just dev`. If the update needs changes in our code, push them to the Dependabot branch in a separate commit, or close the pull request and create an issue for the migration.
4. One approval, as for any pull request, then merge.

Commands you can write as a comment on a Dependabot pull request:

| Comment | Effect |
| --- | --- |
| `@dependabot rebase` | Brings the branch up to date with `main` |
| `@dependabot recreate` | Rebuilds the pull request from scratch and drops any commits pushed to it |
| `@dependabot ignore this major version` | No more pull requests for this major version, for example when we postpone a migration (single-dependency pull requests only) |

### Handle a Dependabot alert

An alert means that a version we use has a published vulnerability. Open it from **Security and quality** → **Dependabot**: it shows the package, the vulnerable and the fixed versions, the severity and the advisory.

1. **A security update is open:** review and merge it like a version update.
2. **No fix yet, or the fix needs code changes:** create an issue `[TTVZ][Security] …` with the link to the alert.
3. **The fix is in a package that another package pins to an older version** (Dependabot says it *has taken too long to create an update*, or opens nothing): override the version for the package that asks for it, in `overrides` of `frontend/package.json`, for example `"archiver-utils": { "glob": "^14.0.6" }`, then run `npm install` in `frontend/`. Check with `npm ls <package> --all` that no old version is left. npm keeps a version that is already in `package-lock.json`, so if one is left, delete its entry from `package-lock.json` and run `npm install` again. Run `npm ci`, `npm run lint`, `npm test`, `npm run auth:ci`, `npm run build` and `npm audit`, and say in the pull request which override fixes which alert. Remove an override once the parent package asks for a fixed version itself.
4. **We are not affected** (for example, the vulnerable function is never called, or the package is only used in tests): use **Dismiss alert**, pick the closest reason and write in the comment why.

| Severity | What to do |
| --- | --- |
| Critical, High | Merge the fix before any other pull request |
| Medium | Merge the fix within a week, or create an issue |
| Low | Let the next version update fix it, or dismiss it with a reason |
