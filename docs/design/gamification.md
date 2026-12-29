# Gamification design

> **Status:** proposal by the tech lead. The numbers are starting values, kept in the database (`app_settings`, edited from the admin panel, see [admin-panel.md](admin-panel.md)), not in code, so they can be tuned without a deployment. The theme (space) is a working choice; the frontend teammate may rename and restyle everything.

Audience: **beginners in Python**. The design pushes users to go in order, solve a few problems every day and see their progress.

## Rules at a glance

- XP is awarded only from a server verdict on a user's first solve of a problem across revisions. Repeat practice does not award XP.
- Streak, badges and unlocks are derived from stored server results. They are never set by a client request.
- A "day" is the user's own calendar day (their time zone).

## XP and levels

| Difficulty | XP (first solve only) |
| --- | --- |
| Easy | 10 |
| Medium | 20 |
| Hard | 40 |

| Level | Rank | Total XP needed |
| --- | --- | --- |
| 1 | Cadet | 0 |
| 2 | Pilot | 30 |
| 3 | Navigator | 80 |
| 4 | Engineer | 150 |
| 5 | Captain | 250 |
| 6 | Commander | 400 |

Calibrated for about 30 problems (15 Easy, 10 Medium, 5 Hard = 550 XP). Recalibrate when the real number of problems is known. At most `dailyXpCap` XP (start value 200) is awarded per day of the user's time zone; a solve above the cap still counts as solved but gives only what is left, possibly 0. There is no daily limit on solved problems.

**Hints lower the XP.** Each hint revealed before the first accepted solve of a problem reduces that solve's XP (start value: 25% per hint, at most 3 hints, so with all three hints the user gets 25% of the XP). XP is a whole number, rounded down (10 XP with one hint is 7). The values are settings. Hints revealed after the problem is solved cost nothing.

## Daily streak

- The streak grows by one for each day with at least one **accepted** submission, counted in the user's time zone.
- Missing a day resets it to 0, unless a streak freeze is used (below).
- The profile shows the current streak, the longest streak and the activity grid (one cell per day, colored by the number of accepted submissions).

## Unlocks

| Unlock | Condition | Notes |
| --- | --- | --- |
| **Medium problems** | 10 Easy problems solved | Locked problems stay **visible** with a message such as "4 more Easy problems to unlock". Hard problems open the same way after 5 Medium solved (`mediumSolvesToUnlockHard`). Solved problems stay open. |
| **Streak freeze** | Reach level 3 (Navigator) | The user holds at most 1 freeze. It is used **automatically** when exactly one day was missed, and is then gone. It is granted once; more freezes at higher levels are not decided. |
| **Next stage** | Configured share of the previous stage solved | A stage unlock is recorded permanently in `user_stage_unlocks`. |

## Badges (first set of 6)

Each badge is a row in a `badges` table with a rule type and a threshold; the server evaluates the rules after every verdict. A badge is awarded once (`user_badges` has a unique pair of user and badge).

| Badge | Rule | Rule type |
| --- | --- | --- |
| First Launch | first accepted submission | `SOLVED_COUNT >= 1` |
| Cadet Training | 10 Easy problems solved | `SOLVED_EASY >= 10` |
| In Orbit | 7-day streak | `STREAK >= 7` |
| Sharpshooter | 5 problems solved on the first attempt **without hints** | `FIRST_TRY_SOLVED >= 5` |
| Beyond the Belt | first Medium problem solved | `SOLVED_MEDIUM >= 1` |
| Mission Complete | every problem of one sector solved | one complete sector |

A 30-day streak badge is left out on purpose: nobody can earn it before a demo.

## Curriculum

Languages contain stages, stages contain sectors, and each problem has a position within a sector. The learner list groups problems by stage and sector. "Mission Complete" uses the sector boundary.

## What the backend needs

- `problems` supplies the placement and stable identity. The published `problem_revisions` row supplies the difficulty for the current content.
- `submissions` and the result per test; "first attempt" is derived from the order of a user's submissions for a problem.
- `hints` and `hint_reveals` (user, hint, time): the XP penalty and the Sharpshooter rule use the reveals made before the first accepted solve.
- `xp_events` and the user XP total, `user_streaks`, `activity_days`, `badges`, `user_badges` and `user_stage_unlocks`.
- All of it is computed after a verdict, in one transaction, so a verdict is never counted twice.

## Open points

- Which levels grant a streak freeze after level 3.
- Names and art: decided by the frontend teammate in the UI design.
