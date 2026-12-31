<div align="center">

# 🚀 Kodeling

**Learn Python by solving missions, earn stardust, keep your orbit alive.**

A LeetCode-style learning platform for **Python beginners**: solve programming problems in the browser, get instant feedback on every test, and rise from Cadet to Commander.

![Java](https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?logo=typescript&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?logo=docker&logoColor=white)

University project for **Software Engineering II**, built by team **TTVZ**.

</div>

---

## Contents

- [What is it](#what-is-it)
- [Quick start](#quick-start)
- [Daily workflow](#daily-workflow)
- [How it fits together](#how-it-fits-together)
- [Tech stack](#tech-stack)
- [Repository layout](#repository-layout)
- [Configuration](#configuration)
- [Firebase Authentication setup](#firebase-authentication-setup)
- [Troubleshooting](#troubleshooting)
- [Documentation map](#documentation-map)
- [Working in the team](#working-in-the-team)

## What is it

Users log in, pick a problem, write code, submit it and see exactly **which tests passed and why the others failed**. Progress is rewarded with gamification, themed around space (a working theme: the team decides the final look and names):

| Mechanic | Theme |
| --- | --- |
| Problems | Missions, grouped in sectors (topics) |
| XP | Stardust ✨ |
| Levels | Cadet, Pilot, Navigator, Engineer, Captain, Commander |
| Daily streak | Days in orbit 🛰️ |
| Activity | A star map: one star per day, brighter when you solve more |
| Badges | Six mission patches, from *First Launch* to *Mission Complete* |
| Unlocks | Medium problems open after 10 Easy ones, a streak freeze at level 3, ship and profile cosmetics |

Hints cost stardust: each hint revealed before you solve a problem lowers its XP. Admins add problems, hints and settings from an admin panel, so nothing is hard-coded. See [docs/design/gamification.md](docs/design/gamification.md) and [docs/design/admin-panel.md](docs/design/admin-panel.md).

New to the project? Read [docs/overview.md](docs/overview.md) first.

The MVP flow: **log in → pick a problem → write code → submit → see results → streak and XP update.**

## Quick start

### 1. Install the basics

You need three things before anything else; `just setup` takes care of the rest.

| Tool | Why | Install |
| --- | --- | --- |
| [Git](https://git-scm.com) | clone and contribute | your package manager or the website |
| [just](https://github.com/casey/just#installation) | the command runner used everywhere in this repo | Windows: `winget install Casey.Just`<br>macOS: `brew install just`<br>Debian/Ubuntu: `sudo apt install just`<br>Fedora: `sudo dnf install just` |
| [Docker](https://www.docker.com/products/docker-desktop/) | runs PostgreSQL locally | Docker Desktop (Windows, macOS) or Docker Engine (Linux). **Install it yourself**, `just setup` only checks it |

Open a **new terminal** after installing, so the new commands are found.

If you use Node.js 22, install **22.22.2 or newer in the 22.x series** for the frontend tests. The setup scripts check only the Node.js major version. Use `node --version` to check the full version.

### 2. Get the code and set up

```bash
git clone https://github.com/Kerolly/software_engineering_II.git
cd software_engineering_II
just setup
```

`just setup` is safe to run as many times as you like. It:

1. checks for **JDK 25** and a **Node.js major version of at least 22** and offers to install what is missing (winget on Windows, Homebrew on macOS; on Linux it tells you what to install),
2. creates your local `.env` from `.env.example` (never committed),
3. downloads the Maven and npm dependencies ([mprocs](https://github.com/pvolok/mprocs), which `just dev` uses, is one of them),
4. pulls the Docker images, and warns you at the end if Docker is missing or not running.

> If it installed a tool, **open a new terminal and run `just setup` again** to finish.

### 3. Start everything

Start Docker, then:

```bash
just dev
```

This starts PostgreSQL in Docker, installs frontend dependencies, then runs Spring, Vite and the Firebase Auth emulator on your machine.

They all run in one terminal with [mprocs](https://github.com/pvolok/mprocs) (`mprocs.yaml`): the servers are listed on the left, and the output of the selected one is on the right.

| Key | What it does |
| --- | --- |
| `↑` / `↓` | Select a server |
| `r` | Restart the selected server |
| `x` / `s` | Stop / start the selected server |
| `Ctrl+A` | Switch between the list and the output |
| `q` | Stop everything and quit |

`Ctrl+C` stops only the selected server. After a change in `.env`, quit with `q` and run `just dev` again: `r` restarts the server with the old values.

| Service | URL | Notes |
| --- | --- | --- |
| Frontend | http://localhost:5173 | Vite dev server; `/api` is proxied to the backend |
| Backend | http://localhost:8080 | Health: `/healthz`, OpenAPI: `/v3/api-docs` (local development only) |
| PostgreSQL | `localhost:5432` | Database `kodeling` |
| Auth emulator | `http://127.0.0.1:9099` | Email/password REST API for `demo-kodeling` |
| Emulator UI | http://127.0.0.1:4000/auth | Inspect local test accounts |

Press `q` in the `just dev` terminal, with the list selected, to stop the host processes. Use `just down` to stop the development PostgreSQL container when you have finished with it.

## Daily workflow

Run `just` with no arguments to list every command. The ones you will use most:

| Command | What it does |
| --- | --- |
| `just dev` | Start PostgreSQL, backend, frontend and Auth emulator |
| `just auth-smoke` | Register a fictitious account and sign in to the running emulator |
| `just dev-backend` / `just dev-frontend` | Run only one of the apps on your machine |
| `just preview` | Build the frontend and serve it on `localhost:4173` with the security headers of production (needs `just dev` running) |
| `just infra` (alias `just up`) | Start only PostgreSQL |
| `just down` | Stop the Docker services |
| `just restart [service]` | Restart the Docker services, or just one |
| `just logs [service]` | Follow the logs of the Docker services |
| `just ps` | Show the status of the containers |
| `just test` | Run all tests (backend and frontend) |
| `just test-backend` / `just test-frontend` | Run one side only |
| `just grader` | Start the grader (code execution) in Docker on `localhost:8090` |
| `just test-grader` | Build the grader and run its tests, the malicious payloads included |
| `just lint` | Run the linters (frontend: oxlint) |
| `just lint-backend` | Run Checkstyle on the backend |
| `just gen-api` | Regenerate `backend/openapi.json` from the backend OpenAPI spec, and the frontend API client from it |
| `just db-shell` | Open `psql` in the application database |
| `just db-reset` | **Delete all local data** (asks for confirmation) |
| `just setup` | Check and install what the project needs |


## How it fits together

```mermaid
flowchart LR
    B[Browser] -->|5173| F[Frontend<br/>Vite + React]
    F -->|/api proxy| A[Backend<br/>Spring Boot :8080]
    A --> P[(PostgreSQL :5432)]
    S[Auth smoke test] -->|email/password| E[Auth emulator :9099]

    subgraph host["Your machine"]
      F
      A
      S
      E
    end
    subgraph docker["Docker"]
      P
    end
```

- Vite proxies browser requests under `/api` to Spring. The smoke test talks directly to the Auth emulator.
- The application login screen and backend token validation are tracked in issues #28 and #26 respectively.

## Tech stack

| Layer | Technology |
| --- | --- |
| Backend | Java 25, Spring Boot, Maven, Spring Data JPA, Flyway, springdoc-openapi |
| Frontend | React, TypeScript, Vite, Tailwind CSS, DaisyUI, Vitest (TanStack Query, Axios, Orval and Zod come with the first endpoints) |
| API client | Generated with Orval from `backend/openapi.json` |
| Auth | Firebase Authentication (email/password), Firebase CLI Auth emulator for development and CI |
| Database | PostgreSQL 18 |
| Tooling | Docker Compose, just, GitHub Actions |
| Hosting | **Not decided yet**, free tiers only (a static frontend host, a Docker host for the backend and PostgreSQL as a hosted service) |

## Repository layout

```text
backend/              Spring Boot API (Maven)
frontend/             React + Vite app
grader/               Code execution service: Deno with Pyodide (see grader/README.md)
docs/                 Documentation and design documents
scripts/              Machine setup and the Firebase Auth smoke test
tools/grader-probe/   The grader's hosting test on Render and its benchmark scripts
.github/              PR template, CI workflows, Dependabot configuration
docker-compose.yml    Development services: PostgreSQL, and the grader on demand
firebase.json         Local Firebase Auth emulator and UI
justfile              All project commands
.env.example          Template for your local .env
```

## Configuration

All configuration comes from environment variables. `.env.example` is committed with placeholder values; your `.env` is local and ignored by git. `just` loads it automatically.

- Never commit `.env`, passwords or tokens.
- A new variable always gets an entry in `.env.example`.

## Firebase Authentication setup

The registered web app belongs to **Kodeling** (`kodeling-ttvz`), on the Spark plan. Email/Password sign-in is enabled. Its cloud auth domain is `kodeling-ttvz.firebaseapp.com`.

| Environment | Project and configuration |
| --- | --- |
| Local development | `just dev` explicitly starts `demo-kodeling`. The Firebase block in `.env.example` contains fictitious Web SDK values, the backend emulator host (host and port) and the client emulator URL (including `http://`). |
| CI | The frontend job uses the locked CLI and `npm run auth:ci`. The CLI starts an ephemeral `demo-kodeling` emulator, runs the same smoke test and shuts down. This uses no Firebase login, real account, service account key or Actions secret. |
| Production configuration | Use `kodeling-ttvz` and supply the registered app's Web SDK values through the deployment environment. Omit both emulator variables. Emulator tokens are unsigned and production token validation must always reject them. |

### Run a local sign-in

1. Follow [Quick start](#quick-start) for Docker, JDK 25, `just` and Node.js (minimum **22.22.2** on the 22.x series). The frontend npm dependencies include the pinned Firebase CLI. The first run needs network access to download any missing packages and the Emulator UI.
2. On a new checkout, `just setup` creates the local `.env`. If you already have one, edit **only the Firebase block** in your own file to match the demo values in `.env.example`. Preserve your database settings and other local overrides. Leave `FIREBASE_SERVICE_ACCOUNT_JSON` empty.
3. Run `just dev` from the repository root and wait for the emulator to report ready. In a second terminal at the root, run `just auth-smoke`. To work on Auth alone after setup, use `npm --prefix frontend run auth:emulator`.
4. Expect `PASS: emulator email/password sign-in`. Each run creates a unique fictitious account, signs in with a separate request and checks the user ID and the presence of an ID token. You can inspect the account in the [local Emulator UI](http://127.0.0.1:4000/auth).
5. Press `q` in the `just dev` terminal, with the list selected (`Ctrl+C` if you started only the emulator). Emulator accounts are ephemeral. To stop PostgreSQL as well, run `just down`.

For the future frontend integration (#28), initialize the Web SDK with the `VITE_FIREBASE_*` app configuration. In development, call `connectAuthEmulator(auth, import.meta.env.VITE_FIREBASE_AUTH_EMULATOR_URL)` immediately after `getAuth(app)`, before any Auth operation. Fail startup if the development emulator URL is missing. The production build must never connect to the emulator. Vite exposes `VITE_*` values to the browser. The team keeps real Web configuration outside Git even though it is public client configuration.

### Backend ID token validation

`just dev` and `just dev-backend` select the Spring `local` profile. The Auth emulator uses
`demo-kodeling` and `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`. Unsigned tokens are accepted
only with this configuration and explicit local/test profiles. In production omit the emulator
host and set `FIREBASE_PROJECT_ID` (defaults to `kodeling-ttvz`). The API verifies RS256 signatures
against Google's cached Firebase JWKS. Both modes require the project issuer and audience, a
nonblank subject and all three Firebase timestamps. Clock skew tolerance is zero. Keep host clocks
synchronized. The Admin SDK initializes lazily for administrative operations using
`FIREBASE_SERVICE_ACCOUNT_JSON` in production.

The root `/healthz` endpoint serves aggregate Actuator health, including database connectivity.
Ping, health and API documentation support anonymous GET requests. Other routes require a Bearer
ID token. The backend checks the local user's status and role in PostgreSQL on each protected
request. Blocked users receive `403`. Administrative routes require the local `ADMIN` role.
While an initial password change is required, the only permitted protected operation is
`POST /api/v1/me/password`.

The future Admin Panel must reject demotion of an administrator whose email is listed in
`ADMIN_BOOTSTRAP_EMAILS`. An administrator promoted through the panel can be demoted to
`USER` if their email is outside that list and another admin remains.

With bootstrap emails configured, local startup waits for the Auth emulator to report ready
before processing accounts. If it stays unavailable, startup fails. Each email has its own
database transaction. A later failure stops startup and preserves earlier commits.

### Temporary Firebase CLI security override

`frontend/package.json` pins `tar@8.1.7` for `firebase-tools@15.39.0` to address the high-severity findings from `npm audit`. The CLI declares `tar@^7.5.21`, so this override crosses a major-version boundary. The team verified Auth Emulator startup and email/password sign-in with the override using `just dev`, `just auth-smoke` and `npm run auth:ci`.

The audit advisories include a symlink escape and two resource-exhaustion issues. See [GHSA-4pf9-5fpx-xmr6](https://github.com/advisories/GHSA-4pf9-5fpx-xmr6), [GHSA-7c32-79xj-j3jp](https://github.com/advisories/GHSA-7c32-79xj-j3jp) and [GHSA-5qxq-cgm8-6j7r](https://github.com/advisories/GHSA-5qxq-cgm8-6j7r).

Remove the override once the project upgrades to a Firebase CLI release whose declared dependency range supports a patched `tar`. From `frontend/`, check the resolved version with `npm ls tar`, then rerun `npm audit` and `npm run auth:ci`.

### Access to the cloud project

All current teammates have IAM access through their individual Google accounts. A team member temporarily owns the project through a personal Google account until ownership can move to a team-managed account. Future teammates should send the current project owner their individual Google account address and the access they need. The owner opens **Project settings → Users and permissions** in Firebase Console, adds the member and grants the minimum role needed. The member then confirms access to `kodeling-ttvz` with that account. For the ownership handover, grant the team-managed account ownership and verify its access before removing the temporary owner's role.

No service account key has been generated. Local development and CI use the emulator with the service account setting empty. Any future server-side credential belongs in the deployment's secret store. Keep private keys, passwords, tokens and Firebase debug logs out of Git and CI artifacts.

## Troubleshooting

| Problem | What to do |
| --- | --- |
| `just: command not found` | Install just (see [Quick start](#1-install-the-basics)) and open a new terminal. |
| A tool installed by `just setup` is "not found" | Open a **new terminal**, so `PATH` and `JAVA_HOME` are refreshed, and run `just setup` again. |
| Docker is not installed / not running | Install or start Docker Desktop, then run `just infra` again. `just setup` only warns, it does not install Docker. |
| `port is already allocated` on 5432 | Another PostgreSQL (or an old container) uses the port. Stop it, or set `POSTGRES_PORT` **and** the port inside `SPRING_DATASOURCE_URL` in your `.env`. |
| Backend cannot connect to the database | Run `just ps` and wait for `postgres` to be `healthy`. Check that `.env` matches `.env.example`. |
| Auth port 9099 or UI port 4000 is busy | Check for another emulator terminal. Stop your own instance before restarting: `q` in `just dev`, `Ctrl+C` if you started only the emulator. On Windows, `netstat -ano` shows listener PIDs. On macOS/Linux, use `lsof -nP -iTCP:9099 -sTCP:LISTEN` (repeat for 4000). |
| Auth smoke test cannot connect | Wait for the Auth emulator's ready message. For an isolated check, stop your interactive emulator first, then run `npm --prefix frontend run auth:ci`. |
| Wrong Java version | Run `java -version` and check your `JAVA_HOME`. The backend needs JDK 25; an older JDK earlier in `PATH` or in `JAVA_HOME` wins. |
| `Permission denied` on `mvnw` or `setup.sh` (macOS/Linux) | Run `chmod +x backend/mvnw scripts/setup.sh`. |
| Something is badly broken locally | `just db-reset` deletes all local data and starts clean. |

## Documentation map

| Document | What is in it |
| --- | --- |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Team workflow, issues, branch, commit and pull request rules |
| [docs/api-conventions.md](docs/api-conventions.md) | Rules for every HTTP endpoint, with an example |
| [CLAUDE.md](CLAUDE.md) | Project context for Claude Code and other AI assistants (stack, commands, security rules, open decisions) |
| [docs/design/code-execution.md](docs/design/code-execution.md) | How code is run and verified, and how we limit cheating |
| [docs/design/grader.md](docs/design/grader.md) | The grader service: its contract with the backend, limits, security controls, hosting test and implementation outline |
| [SECURITY.md](SECURITY.md) | How to report a security problem privately, and the rules for testing |
| [docs/security/findings.md](docs/security/findings.md) | Security findings: proof of concept, fix, and the git tags of the vulnerable and fixed code |
| [docs/overview.md](docs/overview.md) | **Start here for the app itself**: what it does, user and admin journeys, parts of the system, glossary, and what to read for each kind of work |
| [docs/design/gamification.md](docs/design/gamification.md) | XP, levels, streak, unlocks and badges |
| [docs/design/admin-panel.md](docs/design/admin-panel.md) | Admin panel: problems, hints, users, settings |
| [docs/design/style-guide.md](docs/design/style-guide.md) | Kodeling design system: theme tokens, typography, components, and links to the prototype, screenshots and assets |
| [docs/problem-template.md](docs/problem-template.md) | How to write a problem |
| [docs/roadmap.md](docs/roadmap.md) | The first big tasks of each teammate, in order, with dependencies |
| [.github/pull_request_template.md](.github/pull_request_template.md) | The checklist every pull request starts with |
| [.github/workflows/ci.yml](.github/workflows/ci.yml) | Continuous integration: backend, frontend and naming checks |
| [.github/workflows/codeql.yml](.github/workflows/codeql.yml) | CodeQL security scanning of the Java, TypeScript and workflow code |
| [.github/dependabot.yml](.github/dependabot.yml) | Dependabot: monthly version updates and security updates for Maven, npm and GitHub Actions |

## Working in the team

The short version, in full in [CONTRIBUTING.md](CONTRIBUTING.md):

| | Format | Example |
| --- | --- | --- |
| Issue | `[TTVZ][Area] Description` | `[TTVZ][Auth] Implement login with Firebase` |
| Branch | `type/<nr>-short-description` (`<nr>` is the issue number) | `feat/58-login-with-firebase` |
| Commit | `type(scope): description` | `feat(auth): add login button to navbar` |
| Pull request | `#<nr> Description` | `#58 Implement login with Firebase` |

Before opening a pull request, run `just lint` and `just test`. CI runs the same checks and must be green; [CI checks](CONTRIBUTING.md#ci-checks) explains what it runs and how to read a failed run.
