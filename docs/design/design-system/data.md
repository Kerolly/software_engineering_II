# Data

The product data and rules that the screens show. The source is the team repository (`Kerolly/software_engineering_II`, `docs/` and `problems/`). Rows marked *proposal* are not decided there yet. The numbers (Stardust per difficulty, rank thresholds, unlock rules, hint cost, patch thresholds) are defaults: admins change them in Settings, so the app reads them from the API and never hard-codes them ([gamification.md](../gamification.md), [admin-panel.md](../admin-panel.md)).

## Structure

Language (track) → Stage → Sector → Mission

| Level | Now | Later |
| --- | --- | --- |
| Language | Python | JavaScript, C++ (tests are JSON values, so the same mission can be solved in another language; only the starter code and the reference solution change) |
| Stage | Stage 1 · Foundations | Stage 2 · Core Python (Files, Errors, Classes, Modules), Stage 3 · Algorithms (Searching, Sorting, Recursion, Two pointers) — *proposal* |
| Sector | 6 sectors | 3–6 missions each |

## Stage 1 · Foundations: 25 missions

| Sector | Planet | Missions (Easy / Medium / Hard) |
| --- | --- | --- |
| 01 Basics | green rock | Even or odd · The largest of three · Leap year · Letter grade (E) · Kind of triangle (M) |
| 02 Loops | blue, ringed | Sum from 1 to n · Sum of even numbers · Count the digits (E) · Collatz steps (M) |
| 03 Strings | violet | Reverse a string · Count the vowels (E) · Palindrome sentence · Run-length encoding (M) · Balanced brackets (H) |
| 04 Lists | amber, ringed | Count the positive numbers · Remove duplicates (E) · Second largest (M) · Spiral order (H) |
| 05 Dictionaries | rust rock | Letter count · Capitals and countries (E) · Most frequent word (M) · Group the anagrams (H) |
| 06 Functions | ice | Prime number (E) · Fibonacci number (M) · Flatten a nested list (H) |

In total: 14 Easy, 7 Medium, 4 Hard. A mission is a function `solve(...)`. All tests are visible. Each mission has up to 3 hints.

## Stardust and ranks

| Difficulty | Stardust |
| --- | --- |
| Easy | 10 |
| Medium | 20 |
| Hard | 40 |

Revealing a hint before you solve lowers the Stardust you get. A full run of Stage 1 is worth 440 Stardust.

| Level | Rank | From |
| --- | --- | --- |
| 1 | Cadet | 0 |
| 2 | Pilot | 30 |
| 3 | Navigator | 80 (unlocks the Cryo Shield) |
| 4 | Engineer | 150 |
| 5 | Captain | 250 |
| 6 | Commander | 400 |

## Unlocks

- Medium opens after **10 Easy** missions solved.
- Hard opens after **5 Medium** missions solved.
- The next stage opens after the previous one is finished (the share is a setting, start value 100%).

## Days in orbit

- One accepted solution in a day counts that day.
- The **Cryo Shield** (from level 3) covers one missed day automatically.
- The star map shows 12 or 26 weeks, with one star per day. A star is brighter when you had more accepted solutions that day.

## Mission patches (6)

Each patch is a row with a rule type and a threshold (`docs/design/gamification.md`). The server checks the rules after every verdict, and awards a patch once. Admins change the thresholds and turn patches on or off in Settings; changing a threshold never takes a patch back.

| Code | Patch | How to earn it | Rule type | Default | Shape |
| --- | --- | --- | --- | --- | --- |
| KD-01 | First Launch | Your first accepted solution | `SOLVED_COUNT` | 1 | circle, rocket |
| KD-02 | Cadet Training | Solve 10 Easy missions | `SOLVED_EASY` | 10 | shield, chevrons |
| KD-03 | In Orbit | Keep a 7-day streak | `STREAK` | 7 | circle, ringed planet |
| KD-04 | Sharpshooter | Solve 5 missions on the first try, without hints | `FIRST_TRY_SOLVED` | 5 | hexagon, target |
| KD-05 | Beyond the Belt | Solve your first Medium mission | `SOLVED_MEDIUM` | 1 | rounded square, asteroid belt |
| KD-06 | Mission Complete | Solve every mission in one sector | `TOPIC_COMPLETED` | 1 | pentagon, flag on a planet |

## Admin: adding a problem

The fields follow `docs/problem-template.md`. A problem moves from Draft to Published to Archived.

1. Choose where it lives: stage, sector and position. Its number is sector.position, for example `02.05`.
2. Write the title (the slug is filled in from it, kebab-case), the difficulty (it sets the Stardust), the statement in Markdown and the function `def solve(...)`.
3. Add the tests. `args` is the JSON list of arguments (`[[1, 2, 3]]` for one list); `expected` is a JSON value; every test needs a short description, because learners see all tests.
4. Add 1 to 3 hints, from a nudge to almost the answer.
5. Write the starter code and the reference solution (one pair per language; Python now).
6. Dry run: the grader runs the reference solution against every test. It is not stored as a submission and gives no Stardust.
7. Preview the problem as a learner, then publish. Publish stays disabled until every check passes.

Blocking a user asks for an optional reason (submission spamming, cheating or shared solutions, abusive content, other). An admin cannot block themselves. Self-demotion is allowed when another active admin remains and the account is outside the bootstrap email list.

## Sample user (prototype)

AstralCoder · Navigator, level 3 · 90 Stardust · 9 of 25 solved (9 Easy) · 12 days in orbit, best 19 · member since May 2026. Solving "Sum of even numbers" gives the 10th Easy: Medium unlocks, Cadet Training is earned, +10 Stardust.

## Kept in the prototype although the repo says "Not now"

Leaderboard (weekly, by Stardust) and Daily transmission (one mission a day).
