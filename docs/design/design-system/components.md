# Components

The building blocks of the prototype, with the tokens each one uses. The names match the CSS classes in the prototype, so they are easy to find.

## Buttons

| Kind | Use | Look |
| --- | --- | --- |
| Primary | One main action per view (Continue mission, Publish) | `accent` fill, `accent-ink` text, 44px high (36px small), `radius-inner` |
| Secondary | Other actions (Dry run, Review solution) | `surface` fill, 1px `line-2` edge |
| Quiet | Low-weight actions (Save draft, Cancel) | No fill; `raised` on hover |
| Danger | Only to confirm a destructive action (Block account) | `bad` fill, white text |

A disabled button keeps its shape at 45% opacity. Labels are verbs and say what happens: "Start mission", not "Go".

## Pills and difficulty

- A pill is 22–24px high with `radius-chip`, a soft fill and its strong colour for text: `ok` for Published, Solved and Active; `bad` for Blocked and Archived; neutral for Draft and To do; `accent` for Up next and Attempted.
- Difficulty is always a dot plus the word: Easy (`ok`), Medium (`warn`), Hard (`bad`).
- The language mark is the official Python logo followed by "Python". Languages that are not enabled show a mono tag (JS, C++) and "Later".

## Cards and bands

- A card uses `surface`, `radius-card`, 24px padding and a lit edge. Card titles use the `card-title` style.
- A hero band (Mission Control, profile header, sector map) uses `band`, `radius-band` and a faint starfield. Everything inside it uses `band-ink` and `band-sub`, in both themes.
- A well (`well`) is a recessed area inside a card: the editor, detail panels, form fields.

## Stat tiles

A label with an icon in its meaning colour, a big number (`stat-number`) and a caption underneath. On the profile the four tiles are tabs: clicking one opens a detail panel below it, which fades in and rises 6px.

## Stage bar and route

- **Mission Control** has a segmented stage bar with the language chip to its left, both 42px high. Each tab shows `STAGE n` (`overline`), the name and either "9 of 25" or a lock.
- **Sector page** has a route of the six sectors of the stage, joined by a dashed hairline; the current sector is a raised chip with a larger planet.

## Sector map

Missions sit on a gentle curve across the band. The part already travelled is a solid `accent` line; the rest is a dashed hairline.

| Node | Look |
| --- | --- |
| Solved | `accent` disc with a check |
| Up next | Ring in `accent` with a soft halo |
| To do | Thin light ring with the number in mono |
| Locked | Faint ring with a lock; the label at 55% |

Clicking a node opens the mission card under the band: number, status, description, difficulty, reward, time, topics, the tests and one call to action. On phones the curve becomes a vertical list.

## Mission patch

An embroidered badge, 34–84px. Earned patches are in full colour; the others are greyscale at about 60%, with a lock and a thin progress bar. On hover a patch tilts −4°. Each patch shows its code (KD-01 … KD-06) in `overline`.

## Forms (admin)

- A field is 38px high, `well` fill, 1px `line` edge, `radius-inner`; on focus the edge becomes `accent` with a 3px `accent-soft` ring.
- The label sits above the field at 13px/500. An optional hint follows it in `ink-3`.
- Invalid JSON turns the edge `bad` while you type; a test that fails the dry run shows its reason in `bad` under the row.
- Code fields use `code` on `code-bg`.

## Publish checklist

A card that sits beside the editor and stays in view while you scroll. Each condition is a row with a ring that fills with `ok` and a check when it is met. The primary button stays disabled until every row is done. Below it, "Learners will find it in" shows the path, for example Python › Stage 1 · Foundations › Loops › 02.05.

## Inspector (admin)

A 340px panel that slides in from the right for the selected problem or user. It shows a status pill, a title, properties as rows in an inset, then actions. For a user it also shows progress by stage, patches, recent submissions and the block form; the form asks for a reason before the danger button appears.

## Learner preview (admin)

A full-screen layer over the admin with a warning tag ("Learner preview") and one line saying that nothing is saved and nothing is earned. On the left is the problem exactly as learners see it; on the right, the starter code and the dry run results.

## Menus and the language picker

A menu has `surface`, `radius-sector`, `shadow-menu` and 6px padding. Its items are 2-line rows (name and a short note), and the selected item has an `accent` check. A menu closes on any outside click.
