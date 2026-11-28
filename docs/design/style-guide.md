# Kodeling design system and style guide

> **Status:** proposed (SCRUM-10). The single source of truth for the DaisyUI theme and the UI screens.
> **Product name:** Kodeling (SCRUM-235). Code still uses the `SE2` placeholder until SCRUM-14 is closed; only the theme ids use the new name.
> **UI language:** English. **Default theme:** `kodeling-dark`, with `kodeling-light` as the alternative.
> **Layout:** desktop first (split-pane editor), fully responsive down to 360px.

Everything in this guide is visible in the prototype and in the screenshots:

| What | Where |
| --- | --- |
| Interactive prototype (every screen, both themes, mobile) | [prototype/](prototype/), online at https://claude.ai/artifact/5J7wueCKqmtqzN1NTv5K2f |
| Screenshots (desktop, mobile, light) | [screens/](screens/) |
| Tokens per theme, with usage notes | [design-system/tokens.json](design-system/tokens.json) |
| Ready-to-import Tailwind v4 + DaisyUI v5 theme | [design-system/kodeling-theme.css](design-system/kodeling-theme.css) |
| Brand book, components, product data | [design-system/](design-system/) |
| Logo, planets, mission patches (SVG) | [assets/](assets/) |

---

## 1. Principles

- **Calm, not glowing.** No neon, no glow, no blue-to-purple gradients. Depth comes from a lit top edge on cards and recessed wells, not from shadows or light effects.
- **Refined, not copied.** Large confident titles with tight tracking, plenty of air, one accent colour.
- **Space is the story, not the decoration.** The theme lives in the words and in a few real objects (planets, patches, the star map), never in clip-art or emoji.
- **Everything needed to solve is at hand.** Quiet, fast screens a learner can stay in for hours.

## 2. Vocabulary

| Concept | Word in the UI | Visual |
| --- | --- | --- |
| Problem | **Mission** | Number `sector.position` in mono, e.g. `02.02` |
| Topic | **Sector** | One planet per sector |
| Group of sectors | **Stage** | `STAGE 1` overline |
| XP | **Stardust** | Four-point star, `accent` |
| Daily streak | **Days in orbit** | Flame, `flame` |
| Streak freeze | **Cryo Shield** | Shield |
| Badge | **Mission patch** | Embroidered patch, `KD-01` … `KD-06` |
| Daily problem | **Daily transmission** | Calendar |
| Sector finished | **Mission Complete** | Patch KD-06 |
| Sector page | **Map** | Missions on a route |

Short, concrete sentences that say what happens next ("1 more Easy mission to unlock Medium."). No exclamation marks except on Mission Complete.

## 3. Colour

### DaisyUI themes

The full theme is in [kodeling-theme.css](design-system/kodeling-theme.css). The main slots:

| Token | `kodeling-dark` (default) | `kodeling-light` | Usage |
| --- | --- | --- | --- |
| `base-100` | `#0A0E18` | `#F6F8FC` | Page background |
| `base-200` | `#101726` | `#FFFFFF` | Cards, panels, the problem statement |
| `base-300` | `#161F31` | `#F3F6FB` | Hover, raised rows, table headers |
| `base-content` | `#EDF2F9` | `#0B0F19` | Primary text |
| `neutral` | `#1A2437` | `#EBF0F7` | Chips, tags, empty bars, secondary fills |
| `neutral-content` | `#EDF2F9` | `#0B0F19` | Text **on** `neutral` only |
| `primary` | `#38BDF8` | `#0270AE` | Brand cyan: Submit, main actions, progress, active tab, links |
| `primary-content` | `#0B0F19` | `#FFFFFF` | Text on `primary` |
| `secondary` | `#8B95FA` | `#4F46E5` | Rank pill, rank progress |
| `accent` | `#F5B83D` | `#9B5C00` | Stardust values and icon |
| `info` | `#38BDF8` | `#0270AE` | Informational banners, Cryo Shield |
| `success` | `#34D399` | `#057B55` | `ACCEPTED`, `PASSED`, solved, Easy |
| `warning` | `#F59E0B` | `#A65500` | `PENDING` / `RUNNING`, Medium, unlock messages, hint cost |
| `error` | `#F87171` | `#CD2B2B` | Failing verdicts, Hard, validation errors |

Each `*-content` token is `#0B0F19` in the dark theme and `#FFFFFF` in the light theme.

### Extra tokens (Tailwind classes)

DaisyUI has no slot for these, so the theme file adds them as Tailwind colours:

| Class | Dark | Light | Usage |
| --- | --- | --- | --- |
| `text-muted` | `#9FB0C8` | `#4A5A70` | Secondary text, descriptions, nav links |
| `text-subtle` | `#7D8EA6` | `#5E6D82` | Captions, timestamps, metadata, the footer, `NOT_EXECUTED` rows, editor line numbers |
| `border-line` / `border-line-strong` | `#1D2940` / `#2B3A55` | 8% / 15% ink | Hairlines, card edges / inputs, selected outlines |
| `bg-well` | `#0B111E` | `#F2F5F9` | Recessed areas inside cards: inputs, detail panels |
| `bg-code` | `#0C1220` | `#FBFCFE` | Editor background |
| `text-flame` | `#FB923C` | `#E8590C` | Streak icon (icons only) |
| `bg-band`, `text-band-content`, `text-band-muted` | `#111A2E`, `#EEF2F8`, `#9CB3CC` | same | Hero bands (Mission Control, profile, Map, Mission Complete). They stay navy in both themes, so content on them uses the dark values. |

Muted text never uses `neutral-content`: that token is only for text on `neutral` fills.

### Contrast

Each value below is the **lowest** ratio over `base-100`, `base-200`, `base-300` and `neutral`, so it holds on every page, card, hover row and chip. Everything used as text passes WCAG AA (4.5:1).

| Text | Dark | Light |
| --- | --- | --- |
| `base-content` | 13.8 | 16.7 |
| `text-muted` | 7.0 | 6.1 |
| `text-subtle` | 4.7 | 4.6 |
| `primary` | 7.3 | 4.7 |
| `secondary` | 5.8 | 5.5 |
| `accent` | 8.7 | 4.7 |
| `success` | 8.1 | 4.6 |
| `warning` | 7.2 | 4.7 |
| `error` | 5.6 | 4.6 |

| Pair | Dark | Light |
| --- | --- | --- |
| `primary-content` on `primary` (Submit) | 8.9 | 5.3 |
| `secondary-content` on `secondary` | 7.1 | 6.3 |
| `accent-content` on `accent` | 10.8 | 5.4 |
| `success-content` on `success` | 10.0 | 5.3 |
| `warning-content` on `warning` | 8.9 | 5.4 |
| `error-content` on `error` | 6.9 | 5.3 |
| `neutral-content` on `neutral` | 13.8 | 16.7 |
| `band-content` / `band-muted` on `band` | 15.4 / 8.0 | same |
| Line numbers / comments on `code` | 5.6 / 4.7 | 5.1 / 4.6 |

`flame` is used only for icons (3:1 needed): 6.9 dark, 3.1 light.

### Verdict and test statuses

Statuses are the ones in [api-conventions.md](../api-conventions.md).

| Status | Colour | Treatment |
| --- | --- | --- |
| `ACCEPTED`, per-test `PASSED` | `success` | Check icon; the verdict card shows "Accepted" and the Stardust earned |
| `PENDING`, `RUNNING` | `warning` | Spinner; "Checked again on the server" while grading |
| `WRONG_ANSWER` | `error` | Expected vs. returned value, per test |
| `RUNTIME_ERROR` | `error` | Traceback in the console tab; a memory limit shows its `error.type` |
| `TIME_LIMIT_EXCEEDED` | `error` | Clock icon and the limit that was hit |
| `COMPILE_ERROR` | `error` | Syntax error banner above the tests; tests show as `NOT_EXECUTED` |
| `INTERNAL_ERROR` | `info` on `neutral` | "Something went wrong on our side. Try again." with a retry; never counts against the learner |
| per-test `NOT_EXECUTED` | `text-subtle` on `base-300` | Greyed row with "Not run" |

Difficulty is never shown by colour alone: always a dot plus the word (Easy, Medium, Hard).

## 4. Typography

- **Geist** for the whole interface and **Geist Mono** for code, mission numbers and overlines.
- Self-hosted from npm: `@fontsource-variable/geist` and `@fontsource-variable/geist-mono` (OFL-1.1), imported once in `main.tsx`. No request goes to a third-party font CDN, and the CSP stays strict.
- Numbers in tables and stats use `tabular-nums`.

| Style | Size / line height | Weight | Tracking | Use |
| --- | --- | --- | --- | --- |
| Display | 80px / 1.02 (42px on phones) | 600 | −0.045em | Landing hero only |
| Page title | 48px / 1.08 | 600 | −0.045em | One per screen |
| Section title | 24px / 1.2 | 600 | −0.03em | Panel headings, Mission Complete |
| Stat number | 30px / 1.15 | 600 | −0.04em | Stardust, Solved, Days in orbit |
| Card title | 15px / 1.1 | 600 | −0.01em | Card headings |
| Body | 16px / 1.55 | 400 | 0 | Default text, statements |
| Mission title | 15px | 500 | 0 | Mission names in lists |
| Body small | 14px / 1.55 | 400 | 0 | Hints, secondary text |
| Label | 13px | 500 | 0 | Tags, pills, tabs, difficulty |
| Caption | 12.5px | 400 | 0 | Meta lines, chart axes |
| Code | 14px / 1.6, mono | 400 | 0 | Editor, test inputs |
| Overline | 11px, mono, uppercase | 500 | 0.06em | `STAGE 1`, `KD-01`, `SECTOR 02` |

## 5. Space, shape and motion

- **Spacing:** 4px grid. Tiles 16px padding, cards 24px, hero bands 32px; 12px between cards in a row, 48px between page blocks.
- **Radii are concentric:** chips 6px (`--radius-selector`), buttons, inputs and anything inside a card 8px (`--radius-field`), cards 14px (`--radius-box`), hero bands 16px. Avatars and progress bars are round.
- **Card edge:** a 1px gradient border, brighter on top (white 11%) than at the bottom (4%). On hover the edge brightens; the card does not move.
- **Motion:** one curve, `cubic-bezier(.22, 1, .36, 1)`, 200–500 ms. Progress bars grow from zero, panels fade in and rise 6px. Nothing bounces or loops, except a soft pulse on "today". Everything respects `prefers-reduced-motion`.

## 6. Components

The full list, with the tokens each one uses, is in [components.md](design-system/components.md). The ones every screen relies on:

- **Navbar** (64px, `base-100` at 80% with blur, `border-line`). Left: the logo, then Mission Control, Map (a menu of sectors), Leaderboard, Profile, and Admin for admins. Right: Search (⌘K / Ctrl K command palette), a telemetry capsule (flame + days in orbit, star + Stardust, no emoji), the theme toggle, and the avatar menu. On phones the links move into the avatar menu.
- **Buttons:**
  - **Primary** (`btn-primary`) for the one main action of a view, for example Submit;
  - **Secondary** for Run, which must look clearly different from Submit;
  - **Quiet** (`btn-ghost`) for Reset, Cancel and Save draft;
  - **Danger** (`btn-error`) only to confirm a destructive action such as Block account.
  - Buttons are 44px (36px small) with 8px radius.
- **Pills:** 22–24px, `radius-selector`, soft fill and strong text: `success` Published / Solved / Active, `error` Blocked / Archived, neutral Draft / To do, `primary` Up next / Attempted.
- **Mission row:** a status icon, the number in mono, the title, tags, then difficulty, Stardust and a bookmark. Locked rows stay visible at reduced opacity with the unlock rule ("1 more Easy mission to unlock").
- **Workspace:** a split pane with the statement (Description, Submissions, Notes tabs, the examples, the visible tests and the hints) and the editor. Above the editor: the file tab, a language picker (Python 3.12; JavaScript and C++ shown as "Coming later") and Reset. Below it: a results drawer with per-test rows and a console. Run executes in the browser; Submit is graded on the server.
- **Code editor:** CodeMirror 6 in the prototype, on `bg-code`, with mono 14px / 1.75, `text-subtle` line numbers, a 2px `primary` caret, a soft active-line fill and a `primary` bracket match.
- **Hints:** up to three, revealed in order. Each one asks first: "This mission will award 7.5 Stardust instead of 10."
- **Mission Complete:** a compact dialog on `band` with no scrollbar. It shows the check, the Stardust earned, the rank bar, the new patch, the streak and any unlock, then "Next mission" and "Back to the map".
- **Forms (admin):** 38px fields on `bg-well` with a `border-line` edge. Focus shows a `primary` edge and a 3px soft ring. Invalid JSON shows an `error` edge while typing.

## 7. Gamification visuals

The numbers (Stardust per difficulty, rank thresholds, unlocks, hint cost, patch thresholds) are **admin settings**. The UI reads them from the API and never hard-codes them; see [gamification.md](gamification.md) and [admin-panel.md](admin-panel.md). The defaults are listed in [data.md](design-system/data.md).

- **Ranks:**
  - six levels, Cadet → Pilot → Navigator → Engineer → Captain → Commander;
  - the current rank shows as a `secondary` pill ("Navigator · Level 3");
  - the next rank shows as a thin progress bar with "60 Stardust to go".
- **Mission patches:**
  - the six badges from `gamification.md` (First Launch, Cadet Training, In Orbit, Sharpshooter, Beyond the Belt, Mission Complete) are drawn as embroidered patches, each with its own shape and scene;
  - earned patches are in full colour with the date;
  - the others are greyscale at 60% with a lock and a progress bar ("9 / 10");
  - on hover a patch tilts −4°;
  - SVGs are in [assets/patches/](assets/patches/).
- **Planets:**
  - one per sector, drawn as SVG with a surface texture, a terminator shadow and a rim light;
  - below 64px they switch to a simpler surface, so they stay sharp;
  - locked planets are shown in greyscale.
- **Star map (profile):**
  - one star per day for 12 or 26 weeks, with fixed row heights;
  - a star is brighter with more accepted solutions that day, without glow;
  - selecting a day shows what was solved;
  - today has a soft ring.
- **Days in orbit:**
  - the current streak, the best streak, the last 7 days as checks, and a 4-week strip;
  - the Cryo Shield shows as "Cryo Shield ready" once unlocked.

## 8. Logo and language mark

- **Logo:**
  - four dots growing from left to right (`#1E3448`, `#2A5A8A`, `#3B8FD4`, `#38BDF8` in dark) above "Kodeling" in Geist 700;
  - on hover the dots rise one after another;
  - files are in [assets/logo/](assets/logo/).
- **Language mark:** the official Python logo at 16–20px next to "Python", following the Python Software Foundation trademark policy. Languages that are not available yet show a small mono tag (JS, C++).
- **Icons:** line icons on a 24px grid with a 1.75px stroke, in `currentColor`. No emoji anywhere in the interface.

## 9. Screens

All screens use the same theme and navbar. The screenshots are in [screens/](screens/), and the prototype opens every one of them:

1. **Landing:** the hero with the planet system, a live mission demo, how it works, the sectors and stages, the ranks and patches, and the call to action.
2. **Onboarding:** experience, daily goal and starting sector, then a plan with the first Easy mission.
3. **Mission Control:**
   - the hero with the next mission and the Daily transmission;
   - the stage tabs and sector cards;
   - the mission table with tags, filters and sort;
   - progress, Days in orbit and saved missions.
4. **Map:** the stage route, the sector band with missions on a route, the selected mission card, what you will practise, and the Mission Complete patch.
5. **Workspace:** the statement, tests and hints, the editor, results and console, the submissions history, notes and focus mode.
6. **Mission Complete:** the dialog after an accepted submission.
7. **Leaderboard:** this week and all time, the podium, the full ranking, your position.
8. **Profile:** the header with the four stat tabs and their detail panels, the star map, mission patches, and sectors by stage.
9. **Account:** profile, preferences (theme, editor text size, daily goal), notifications, reset and delete.
10. **Admin:**
    - **Problems:** list and details;
    - **Problem editor:** placement, statement, tests as JSON, hints, starter code and reference solution per language, dry run, and the "Ready to publish" checklist;
    - **Learner preview;**
    - **Curriculum:** languages, stages and sectors;
    - **Users:** details, progress and blocking with a reason;
    - **Settings:** Stardust, ranks, unlocks, patch rules and limits;
    - **Audit log.**
