set windows-shell := ["powershell.exe", "-NoLogo", "-Command"]
set dotenv-load

npm := if os_family() == "windows" { "npm.cmd" } else { "npm" }

# List all commands
default:
    @just --list

# Install and check everything needed for development (run this first)
setup:
    {{ if os_family() == "windows" { "powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1" } else { "bash scripts/setup.sh" } }}

# Start the dev infrastructure (PostgreSQL)
infra:
    docker compose up -d --wait

alias up := infra

# Stop the dev infrastructure (the grader too)
down:
    docker compose --profile grader down

# Restart the Docker services, optionally just one
restart service="":
    docker compose restart {{service}}

# Follow logs, optionally for one service
logs service="":
    docker compose logs -f {{service}}

# Show container status
ps:
    docker compose ps

# Open psql in the application database
db-shell:
    docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'

# Delete all local data (the local database)
[confirm("This deletes ALL local data in the local database. Continue?")]
db-reset:
    docker compose down -v

[private]
db-up:
    docker compose up -d --wait postgres

# Run all tests
test: test-backend test-frontend

# Run Checkstyle and backend tests (starts PostgreSQL if needed)
[working-directory('backend')]
test-backend: lint-backend db-up
    {{mvnw}} -B test "-Dspring.profiles.active=test"

# Start the grader in Docker, on GRADER_PORT (8090)
grader:
    docker compose --profile grader up -d --build --wait grader

# Build the grader and run all its tests: unit tests, the self-check and the malicious payloads
test-grader:
    docker build --target test grader
    docker compose --profile grader run --rm --build grader-tests

# Run the frontend tests
[working-directory('frontend')]
test-frontend: frontend-deps
    {{npm}} test

# Run the linters (frontend: oxlint)
[working-directory('frontend')]
lint: frontend-deps
    {{npm}} run lint

mvnw := if os_family() == "windows" { '.\mvnw.cmd' } else { "./mvnw" }

# Start PostgreSQL in Docker and the backend, frontend and Auth emulator on the host, all in one terminal (mprocs.yaml)
[working-directory('frontend')]
dev: infra frontend-deps
    {{npm}} exec -- mprocs --config ../mprocs.yaml

[private]
[working-directory('frontend')]
frontend-deps:
    {{npm}} install

# Run the backend on the host (needs JDK 25)
[working-directory('backend')]
dev-backend:
    {{mvnw}} spring-boot:run "-Dspring-boot.run.profiles=local"

# Run the frontend on the host (needs Node)
dev-frontend: frontend-deps vite

[private]
[working-directory('frontend')]
vite:
    {{npm}} run dev

[private]
[working-directory('frontend')]
auth-emulator:
    {{npm}} run auth:emulator

# Build the frontend and serve it with the security headers of production (needs `just dev` running)
[working-directory('frontend')]
preview: frontend-deps
    {{npm}} run build
    {{npm}} run preview

# Test email/password sign-in against the running local Auth emulator
[working-directory('frontend')]
auth-smoke:
    {{npm}} run auth:smoke

# Run Checkstyle on the backend
[working-directory('backend')]
lint-backend:
    {{mvnw}} -B checkstyle:check

# Regenerate backend/openapi.json (starts PostgreSQL if needed) and the frontend API client
[working-directory('backend')]
gen-api: db-up && gen-client
    {{mvnw}} -B test "-Dspring.profiles.active=test" "-Dtest=OpenApiSnapshotTest" "-Dopenapi.write=true"

[private]
[working-directory('frontend')]
gen-client: frontend-deps
    {{npm}} run gen-api
