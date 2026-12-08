# Roadmap

The plan for **v0.1.0**: what is done, what is open, and in what order to do it. **The GitHub issues are the source of truth for status and details**; this file shows the order and the reasoning behind it.

- The issue number (`#27`) is the task code. Title format `[TTVZ][Area] Description`, labels `ttvz` plus one type label, milestone `v0.1.0` (see [CONTRIBUTING.md](../CONTRIBUTING.md)).
- The design to follow is the prototype in [design/prototype/](design/prototype/) and its screens in [design/screens/](design/screens/). On any difference, the prototype wins.
- Before any task, read [overview.md](overview.md).

## Done

The design and the foundations are finished: the data model and flows documents, the API foundation, the design system and the app shell, the browser execution spike and the editor choice (CodeMirror 6), the grader and hosting research, the hardened CI, the first problems.

## Open issues

| Who | Issues |
| --- | --- |
| Backend (Tigan) | #30 schema, #25 Firebase, #27 problems, #31 settings, #26 JWT and users, #42 admin problems, #43 admin users, #34 submissions, #36 XP, streak and badges, #37 leaderboard |
| Frontend (Vinter) | #29 problem list, #45 landing and password change, #28 sign in and sign up, #35 problem screen with the editor, #39 profile, #40 leaderboard, #46 mission complete, #44 admin panel |
| DevSecOps (Zbuce) | #32 rename SE2 to Kodeling, #33 grader |

## Order and dependencies

```mermaid
flowchart LR
    I30[#30 Schema] --> I26[#26 JWT and users]
    I30 --> I27[#27 Problems]
    I30 --> I31[#31 Settings]
    I25[#25 Firebase] --> I26
    I25 --> I28[#28 Sign in]
    I26 --> I28
    I26 --> I31
    I26 --> I42[#42 Admin problems]
    I26 --> I43[#43 Admin users]
    I26 --> I45[#45 Landing]
    I27 --> I29[#29 Problem list]
    I27 --> I34[#34 Submissions]
    I33[#33 Grader] --> I34
    I33 --> I42
    I31 --> I34
    I34 --> I36[#36 XP, streak, badges]
    I31 --> I36
    I36 --> I37[#37 Leaderboard API]
    I36 --> I43
    I34 --> I35[#35 Problem screen]
    I27 --> I35
    I35 --> I46[#46 Mission complete]
    I36 --> I46
    I36 --> I39[#39 Profile]
    I37 --> I40[#40 Leaderboard page]
    I42 --> I44[#44 Admin panel]
    I43 --> I44
    I31 --> I44
```

Start right away, in parallel: **#30, #25, #33, #32**, and the frontend pages that can use mock data (**#29, #45**, and the Run part of **#35**). Everything else waits for what points to it.

## Waves

1. **Foundations:** #30 first, then #25. The grader (#33) and the rename (#32) run in parallel. Frontend starts with #29 and #45 on mock data.
2. **Auth and problems:** #27, #31, #26. Frontend: #28, and #39 and #40 on mock data.
3. **Admin:** #42 and #43. Frontend: #44, page by page as the APIs arrive.
4. **Submit and progress:** #34, #36, #37. Frontend: #35, then #46.
5. **Deploy:** the issues are written when the hosting is chosen.

The rename (#32) is best done while few pull requests are open.

## Milestones

The work can stop at any point, because the deadline is not known yet.

1. **Walking skeleton:** sign in, one problem, Run in the browser, Submit judged by the grader, per-test results.
2. **Progress:** XP, levels, streak with freeze, badges, unlocks, hints with the XP penalty, profile, leaderboard.
3. **Admin and content:** admin panel, settings, about 25 problems, polish, deploy.

## Decided

- The grader is a separate Deno and Pyodide service ([design/code-execution.md](design/code-execution.md)). Python only. The function is always `solve`. No hidden tests.
- Editor: CodeMirror 6.
- Problems are grouped by language, stage and sector, as in the prototype, and are created by hand in the admin panel. No bulk import for now.
- Health check at `/healthz`, not the Actuator URL.
- The leaderboard shows this week, this month and this year. The avatar is the initials of the display name.
- Out of v0.1.0: audit log, onboarding, password reset, cosmetics, the Stardust chart, the timer, the Map screen, other languages.

## Open

- Hosting for the frontend, the backend and grader, and the database: decided at deploy, after a real test. Two free services on one host is not verified.
- Rate limiting: values are in the settings ([#31](https://github.com/Kerolly/software_engineering_II/issues/31)); where it is enforced is decided in #34.
- Moving the repository to the team organization, the logo and the final domain.

## Later

- Testing the grader with more malicious payloads.
- Support for more languages than Python.
- Bulk import and export of problems.
