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

### 2. Get the code and set up

```bash
git clone https://github.com/Kerolly/software_engineering_II.git
cd software_engineering_II
just setup
```

`just setup` is safe to run as many times as you like. It:

1. checks for **JDK 25** and **Node 22+** and offers to install what is missing (winget on Windows, Homebrew on macOS; on Linux it tells you what to install),
2. creates your local `.env` from `.env.example` (never committed),
3. downloads the Maven and npm dependencies,
4. pulls the Docker images, and warns you at the end if Docker is missing or not running.

> If it installed a tool, **open a new terminal and run `just setup` again** to finish.

### 3. Start everything

Start Docker, then:

```bash
just dev
```

This starts PostgreSQL in Docker, then the backend and the frontend directly on your machine, so you get instant hot reload.

| Service | URL | Notes |
| --- | --- | --- |
| Frontend | http://localhost:5173 | Vite dev server; `/api` is proxied to the backend |
| Backend | http://localhost:8080 | Health: `/actuator/health`, OpenAPI: `/v3/api-docs` |
| PostgreSQL | `localhost:5432` | Database `se2` |

`Ctrl+C` stops the backend and the frontend. The Docker services keep running; stop them with `just down`.

## Daily workflow

Run `just` with no arguments to list every command. The ones you will use most:

| Command | What it does |
| --- | --- |
| `just dev` | Start Docker services, backend and frontend |
| `just dev-backend` / `just dev-frontend` | Run only one of the apps on your machine |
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
| `just gen-api` | Regenerate `backend/openapi.json` from the backend OpenAPI spec |
| `just db-shell` | Open `psql` in the application database |
| `just db-reset` | **Delete all local data** (asks for confirmation) |
| `just setup` | Check and install what the project needs |


## How it fits together

```mermaid
flowchart LR
    B[Browser] -->|5173| F[Frontend<br/>Vite + React]
    F -->|/api proxy| A[Backend<br/>Spring Boot :8080]
    A --> P[(PostgreSQL :5432)]
    FB[Firebase Auth<br/>hosted, planned]
    B -.->|login, gets ID token| FB
    A -.->|validates JWT| FB

    subgraph host["Your machine"]
      F
      A
    end
    subgraph docker["Docker"]
      P
    end
```

- The frontend and backend run on your machine; PostgreSQL runs in Docker. Authentication is a hosted service (Firebase), so nothing else runs locally.
- The browser only ever talks to one origin. In dev the Vite proxy forwards `/api` to the backend, and in production the hosting platform will do the same (a rewrite rule; the platform is not decided yet).
- Authentication with Firebase is planned. "Run" executes Python in the browser (Pyodide) for instant feedback; "Submit" will be re-executed and judged by the server, see [docs/design/code-execution.md](docs/design/code-execution.md).

## Tech stack

| Layer | Technology |
| --- | --- |
| Backend | Java 25, Spring Boot, Maven, Spring Data JPA, Flyway, springdoc-openapi |
| Frontend | React, TypeScript, Vite, Tailwind CSS, DaisyUI, Vitest (TanStack Query, Axios, Orval and Zod come with the first endpoints) |
| API client | Generated with Orval from `backend/openapi.json` |
| Auth | Firebase Authentication (the backend validates standard JWTs) |
| Database | PostgreSQL 18 |
| Tooling | Docker Compose, just, GitHub Actions |
| Hosting | **Not decided yet**, free tiers only (a static frontend host, a Docker host for the backend and PostgreSQL as a hosted service) |

## Repository layout

```text
backend/              Spring Boot API (Maven)
frontend/             React + Vite app
grader/               Code execution service: Deno with Pyodide (see grader/README.md)
docs/                 Documentation and design documents
scripts/              Setup scripts used by `just setup`
.github/              PR template, CI workflows, Dependabot configuration
docker-compose.yml    Development services: PostgreSQL, and the grader on demand
justfile              All project commands
.env.example          Template for your local .env
```

## Configuration

All configuration comes from environment variables. `.env.example` is committed with placeholder values; your `.env` is local and ignored by git. `just` loads it automatically.

- Never commit `.env`, passwords or tokens.
- A new variable always gets an entry in `.env.example`.

## Troubleshooting

| Problem | What to do |
| --- | --- |
| `just: command not found` | Install just (see [Quick start](#1-install-the-basics)) and open a new terminal. |
| A tool installed by `just setup` is "not found" | Open a **new terminal**, so `PATH` and `JAVA_HOME` are refreshed, and run `just setup` again. |
| Docker is not installed / not running | Install or start Docker Desktop, then run `just infra` again. `just setup` only warns, it does not install Docker. |
| `port is already allocated` on 5432 | Another PostgreSQL (or an old container) uses the port. Stop it, or set `POSTGRES_PORT` **and** the port inside `SPRING_DATASOURCE_URL` in your `.env`. |
| Backend cannot connect to the database | Run `just ps` and wait for `postgres` to be `healthy`. Check that `.env` matches `.env.example`. |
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
