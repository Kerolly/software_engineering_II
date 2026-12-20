# The grader: Deno with Pyodide (docs/design/grader.md). Build from this folder:
#   docker build -t kodeling-grader .
# Stages: pyodide (download and verify), base (code and snapshot), test (unit tests, lint),
# runtime (the image that runs). Both base images are pinned by digest; Dependabot proposes updates.

FROM node:25-bookworm-slim@sha256:81db02c4b671288a03915da9534dbd54f96d0e7c24d80ccc54f5b36b2e684370 AS pyodide
# The same version as the browser's Run. Bump both together, in one pull request (section 6.2).
ARG PYODIDE_VERSION=314.0.8
# npm view pyodide@314.0.8 dist.integrity
ARG PYODIDE_INTEGRITY=sha512-74Wq1kXOC+CCEzAfxuRAO701nAcCMLjf8NrwvWpu8S41dVMXwXmLQ05dYB+F4e46AdnGo0oq7YHSVUpHsoarLQ==
WORKDIR /build
RUN npm pack "pyodide@${PYODIDE_VERSION}" --silent \
 && actual="sha512-$(node -e "process.stdout.write(require('crypto').createHash('sha512').update(require('fs').readFileSync('pyodide-${PYODIDE_VERSION}.tgz')).digest('base64'))")" \
 && if [ "$actual" != "$PYODIDE_INTEGRITY" ]; then echo "pyodide-${PYODIDE_VERSION}.tgz: unexpected checksum $actual" >&2; exit 1; fi \
 && tar -xzf "pyodide-${PYODIDE_VERSION}.tgz" \
 && mv package /pyodide

FROM denoland/deno:2.9.9@sha256:e67caa938875cd44bfa65eb1eca61b5a3f8468da63180d0bdbec293523af3458 AS base
COPY --from=pyodide /pyodide /opt/pyodide
COPY deno.json /opt/grader/
COPY child/ /opt/grader/child/
COPY src/ /opt/grader/src/
WORKDIR /opt/grader
# The memory snapshot: Pyodide started once, without any user code (section 4). The files are
# read-only for everyone, and the child's working directory is empty.
RUN mkdir -p /opt/grader/empty \
 && deno run --no-prompt --allow-read=/opt/pyodide --allow-write=/opt/grader/pyodide.snapshot \
      child/snapshot.js /opt/pyodide /opt/grader/pyodide.snapshot \
 && chmod -R a+rX,a-w /opt/pyodide /opt/grader

# docker build --target test .
FROM base AS test
COPY tests/ /opt/grader/tests/
RUN deno check src/main.ts src/selfcheck.ts \
 && deno lint \
 && deno fmt --check \
 && deno test --allow-env --allow-read tests/unit/

FROM base AS runtime
USER deno
# Build-time check: one child from the snapshot, with the child's flags, grades a correct, a wrong
# and a broken solution. If the snapshot does not load, the build fails.
RUN deno run --no-prompt --allow-all src/selfcheck.ts
ENV PORT=8090
EXPOSE 8090
# --allow-all: the parent starts the children and reads /proc for the memory watchdog. It never
# runs user code; the children get every permission denied (src/child.ts).
CMD ["deno", "run", "--no-prompt", "--allow-all", "src/main.ts"]
