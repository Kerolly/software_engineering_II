# Security findings

The register of the security problems found in this project: in reviews, by the scanners (CodeQL, Dependabot) or by testing. Each finding has an ID, a proof of concept, a fix, and two git tags that mark the code before and after the fix, so anyone can check out both states and reproduce the problem and the fix.

A finding is not a judgement on whoever wrote the code. Most of them are caught in review, before they reach `main`, which is the point of reviewing.

## Rules

- Proofs of concept run **only against a local instance** (`just dev`). Never against a hosted service, a teammate's machine or a system that is not ours.
- No real accounts, passwords, tokens or user data in a proof of concept or in this file.
- A finding that is still open on `main` and is serious (critical or high) is described here only once it is fixed. Until then it lives in a Jira task `[TTVZ][Security] …`.

## Git tags

| Tag | Points to |
| --- | --- |
| `audit/F-NN-vulnerable` | A commit where the finding reproduces. It can be on a pull request's branch: the tag keeps the commit after the branch is deleted. |
| `audit/F-NN-fixed` | The first commit where it no longer reproduces, usually the merge of the fix. |
| `audit-baseline` | Later: the MVP on `main` before the security hardening tasks, the reference state for the automated scans. |

Tags are never moved or deleted. To check out a state:

```bash
git fetch --tags
git switch --detach audit/F-01-vulnerable
```

Go back with `git switch main`.

## Severity

The severity is our rating of the risk for this application, with the same levels as in [Code scanning (CodeQL)](../../CONTRIBUTING.md#code-scanning-codeql): critical, high, medium, low. The CVSS 3.1 base score and the CWE are given for reference; the base score does not know what the disclosed information is, so it can be higher than our rating.

## Index

| ID | Title | Severity | Status | Vulnerable | Fixed |
| --- | --- | --- | --- | --- | --- |
| [F-01](#f-01-error-responses-disclose-framework-internals) | Error responses disclose framework internals | Low | Fixed in #13 | `audit/F-01-vulnerable` (`3f10685`) | `audit/F-01-fixed` (`c8d799d`) |

## F-01: Error responses disclose framework internals

| | |
| --- | --- |
| Severity | Low |
| CWE | [CWE-209](https://cwe.mitre.org/data/definitions/209.html) Generation of Error Message Containing Sensitive Information, [CWE-756](https://cwe.mitre.org/data/definitions/756.html) Missing Custom Error Page |
| CVSS 3.1 | 5.3, `AV:N/AC:L/PR:N/UI:N/S:U/C:L/I:N/A:N` |
| Affected | Backend error handling: `GlobalExceptionHandler` and the errors it does not handle |
| Found | Review of #13 (SCRUM-235), before the merge |
| Vulnerable | `audit/F-01-vulnerable` → `3f10685` |
| Fixed | `audit/F-01-fixed` → `c8d799d`, the merge of #13 |

### Description

`docs/api-conventions.md` says that every error is a ProblemDetail with a short message for the client. In `3f10685` this holds only for the errors that `GlobalExceptionHandler` handles, and some of those still copy the exception's own message into `detail`:

1. **404:** `detail` is Spring's internal message, which shows that an unknown API path falls through to the static resource handler.
2. **405 and 406** are not handled by `GlobalExceptionHandler`. A 405 gets Spring Boot's default JSON body (`timestamp`, `status`, `error`, `path`), a 406 an empty body.
3. **A URL that Tomcat rejects** (for example an encoded `/`) gets Tomcat's default HTML error page.
4. **Latent:** `handleBadRequest` returns `ex.getMessage()` for `MethodArgumentTypeMismatchException` and `MissingServletRequestParameterException`. These messages contain Java type names (for example `required type 'java.util.UUID'`). No endpoint in `3f10685` takes a typed parameter yet, so this cannot be triggered over HTTP; it becomes reachable with the first one, such as `GET /api/v1/problems/{id}`.

### Impact

An attacker learns the framework and the server (Spring Boot on Tomcat) and part of how requests are routed, without logging in. This does not give access to anything by itself, but it narrows the search for known vulnerabilities of those components. The inconsistent formats also break the contract that the generated API client relies on.

### Proof of concept

On `audit/F-01-vulnerable`, start the backend (`just infra`, then `just dev-backend`), then:

```bash
curl -i http://localhost:8080/api/v1/does-not-exist
curl -i -X POST http://localhost:8080/api/v1/ping
curl -i -H 'Accept: application/xml' http://localhost:8080/api/v1/ping
curl -i 'http://localhost:8080/api/v1/a%2Fb'
```

Responses observed on 2 December 2026 (headers shortened):

```text
HTTP/1.1 404
Content-Type: application/problem+json
{"detail":"No static resource api/v1/does-not-exist for request '/api/v1/does-not-exist'.","instance":"/api/v1/does-not-exist","status":404,"title":"Resource not found","type":"https://kodeling/errors/not-found"}

HTTP/1.1 405
Allow: GET
Content-Type: application/json
{"timestamp":"2026-12-02T14:42:37.365Z","status":405,"error":"Method Not Allowed","path":"/api/v1/ping"}

HTTP/1.1 406
Content-Length: 0

HTTP/1.1 400
Content-Type: text/html;charset=utf-8
<!doctype html><html lang="en"><head><title>HTTP Status 400 – Bad Request</title>…
```

### Fix

As requested in the review of #13:

- Extend `ResponseEntityExceptionHandler` (or set `spring.mvc.problemdetails.enabled=true`), so 405, 406, 415 and the other framework errors become ProblemDetail.
- Add a last `@ExceptionHandler(Exception.class)` that logs the exception and returns a generic 500 ProblemDetail without its message.
- Use fixed texts in `detail`: for a 404 "Resource not found", for a type mismatch or a missing parameter only the parameter's name.
- The Tomcat HTML page for rejected URLs is produced before Spring sees the request; turning it into ProblemDetail is optional. At least check that it never shows the Tomcat version (it does not in `3f10685`).

### Verification

Checked on 22 December 2026 on `audit/F-01-fixed`, with the same four requests (headers shortened):

```text
HTTP/1.1 404
Content-Type: application/problem+json
{"detail":"Resource not found","instance":"/api/v1/does-not-exist","status":404,"title":"Not found","type":"https://kodeling/errors/not-found"}

HTTP/1.1 405
Allow: GET
Content-Type: application/problem+json
{"detail":"Method 'POST' is not supported.","instance":"/api/v1/ping","status":405,"title":"Method Not Allowed"}

HTTP/1.1 406
Content-Type: application/problem+json
{"detail":"Acceptable representations: [application/json, application/*+json, application/yaml].","instance":"/api/v1/ping","status":406,"title":"Not Acceptable"}

HTTP/1.1 400
Content-Type: text/html;charset=utf-8
<!doctype html><html lang="en"><head><title>HTTP Status 400 – Bad Request</title>…
```

- The 404, 405 and 406 are ProblemDetail, without internal messages. `PingControllerTest` covers the 404 and the 405, `GlobalExceptionHandlerTest` the type mismatch.
- **Accepted:** a URL that Tomcat rejects still gets Tomcat's HTML page. It is sent before Spring sees the request, and it does not show the Tomcat version.
- On `main` after #60, the first two requests answer `401` (also ProblemDetail) when they have no token, because these routes now need a sign in.
