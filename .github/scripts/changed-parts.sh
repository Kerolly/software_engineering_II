#!/usr/bin/env bash
# Decides which parts of the repository a pull request changes, so CI and
# CodeQL run only the checks those parts need (see "CI checks" in
# CONTRIBUTING.md).
#
# Input: the changed paths on stdin, separated by NUL bytes, as printed by
#   git diff -z --name-only --no-renames HEAD^1 HEAD
# Output: one key=value line per part, ready for $GITHUB_OUTPUT:
#   backend   the Backend job
#   frontend  the Frontend job
#   grader    the Grader job (grader/, once it is on main)
#   code      CodeQL: true when any of the parts above is true
#
# The rule is "skip only what is known to be safe to skip": a path that is not
# listed below runs every check. A new file that a build reads (as
# firebase.json did) is therefore checked until someone adds it here.
#
# The paths come from the pull request, so they are only compared with case
# patterns, never run or expanded.
set -euo pipefail

backend=false
frontend=false
grader=false

while IFS= read -r -d '' path; do
  # The first pattern that matches wins.
  case "$path" in
    # Read by no check: documentation, templates and local setup.
    docs/* | .github/ISSUE_TEMPLATE/* | .github/pull_request_template.md \
      | .github/dependabot.yml | scripts/setup.sh | scripts/setup.ps1) ;;
    # The frontend generates its API client from the backend's OpenAPI file.
    backend/openapi.json) backend=true; frontend=true ;;
    backend/*) backend=true ;;
    # The Frontend job also runs the Auth emulator test, which reads these.
    frontend/* | firebase.json | scripts/firebase-auth-smoke.mjs) frontend=true ;;
    grader/*) grader=true ;;
    # Any other path in a folder: the workflows, this script, a new script.
    */*) backend=true; frontend=true; grader=true ;;
    # Files at the root that no check reads.
    *.md | LICENSE | .gitignore | .env.example | docker-compose.yml | justfile) ;;
    # Any other root file (.gitattributes, a new configuration file).
    *) backend=true; frontend=true; grader=true ;;
  esac
done

code=false
if [ "$backend" = true ] || [ "$frontend" = true ] || [ "$grader" = true ]; then
  code=true
fi

printf 'backend=%s\nfrontend=%s\ngrader=%s\ncode=%s\n' "$backend" "$frontend" "$grader" "$code"
