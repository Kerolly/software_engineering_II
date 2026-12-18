#!/bin/bash
# Starts the backend and the grader probe in one container (grader.md, section 5.1).
#   RUN=both (default), backend or grader
#   GRADER_DELAY: seconds to wait before the probe starts (0 = both start together, like a cold wake-up)
#   PORT: the backend's port (default 10000); GRADER_PORT: the probe's port (default 10001)
set -u
RUN="${RUN:-both}"
pids=()

if [ "$RUN" != grader ]; then
  # The backend keeps the container's environment (the database URL and password).
  setpriv --reuid=10001 --regid=10001 --clear-groups \
    /opt/java/openjdk/bin/java $JAVA_OPTS -Dserver.port="${PORT:-10000}" -jar /opt/backend/app.jar &
  pids+=($!)
fi

if [ "$RUN" != backend ]; then
  sleep "${GRADER_DELAY:-0}"
  # The probe: its own user and an empty environment, so the backend's secrets are neither in its
  # environment nor readable in /proc.
  env -i PATH=/usr/local/bin:/usr/bin:/bin DENO_DIR=/tmp/deno-dir DENO_USE_CGROUPS=1 \
    PORT="${GRADER_PORT:-10001}" \
    setpriv --reuid=1993 --regid=1993 --clear-groups \
    bash -c 'cd /opt/grader && exec deno run --no-prompt --allow-all /opt/grader/server.js' &
  pids+=($!)
fi

# When either process exits, stop the container: Render would then restart the whole service.
wait -n "${pids[@]}"
echo "a process exited; stopping the container"
exit 1
