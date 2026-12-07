# Kodeling

Kodeling teaches Python through short coding missions, wrapped in a calm space theme. It works like LeetCode for beginners: you solve a mission, earn Stardust, keep your days in orbit, and move from sector to sector.

This folder records the look of the Kodeling v2 prototype: colours in both themes, type, spacing, radii, the logo, the sector planets and the mission patches.

| File | What it holds |
| --- | --- |
| [tokens.json](tokens.json) | Every token with its value per theme and a usage note |
| [kodeling-theme.css](kodeling-theme.css) | The same tokens as a Tailwind v4 + DaisyUI v5 theme, ready to import |
| [components.md](components.md) | The building blocks and the tokens each one uses |
| [data.md](data.md) | The product data and rules the screens show |
| [../assets/](../assets/) | Logo, planets and mission patches as SVG |
| [../screens/](../screens/) | Screenshots of every screen |
| [../prototype/](../prototype/) | The interactive prototype |

## Principles

- **Calm, not glowing.** No neon, no glow, no blue-to-purple gradients. Depth comes from lit edges (a slightly brighter top edge) and recessed wells, not from shadows or light effects.
- **Refined, in the spirit of Apple, without copying it.** Large confident titles, tight letter spacing, plenty of air, one accent colour.
- **Space is the story, not the decoration.** The theme lives in the words (Mission, Sector, Stardust, Days in orbit) and in a few real objects (planets, patches, star map). It is never clip-art.
- **Everything you need to solve is at hand.** Fast, quiet screens that you can stay in for hours.

## Voice and words

Short, friendly, concrete sentences, in English. Say what happens and what is next ("1 more Easy mission to unlock Medium."). Use no exclamation marks, except on Mission Complete.

| Concept | Word in the UI | Never |
| --- | --- | --- |
| Problem | Mission | Task, exercise |
| Topic | Sector | Category |
| Level of the course | Stage | Module |
| XP | Stardust | Points, XP |
| Streak | Days in orbit | Fire, combo |
| Streak freeze | Cryo Shield | Freeze |
| Badge | Mission patch | Achievement, trophy |
| Daily problem | Daily transmission | Challenge of the day |
| Sector finished | Mission Complete | |

## Colour

- Dark theme first. The page is navy-black (`bg`), cards are `surface` and hover is `raised`.
- The hero bands (`band`, `#111A2E`) stay deep navy in **both** themes and carry a faint starfield. Text on them uses `band-ink` and `band-sub`.
- `accent` (cyan) is the only brand colour. Use it for primary buttons, progress, the active tab and links. Never use it for large background fills.
- Every text colour passes WCAG AA (4.5:1) on every background in both themes; the table is in [style-guide.md](../style-guide.md#contrast).
- Meaning colours are fixed: `ok` for solved and Easy, `warn` for Medium and locked or unlock messages, `bad` for Hard and errors, `gold` for Stardust, `flame` for streak, `indigo` for rank.
- Difficulty is never shown by colour alone: it always has its word (Easy, Medium, Hard) and a dot.

## Type

- **Geist** for everything and **Geist Mono** for code, mission numbers (`02.02`) and overlines (`STAGE 1`, `KD-01`). In the app both are self-hosted from npm (`@fontsource-variable/geist`, `@fontsource-variable/geist-mono`), so no visitor request goes to a third party. The fallbacks are Inter and JetBrains Mono. (The standalone prototype loads them from Google Fonts only because it is a single HTML file.)
- Titles are weight 600 with tight tracking (−0.045em at 48px and up). Body text is 16px with line height 1.55.
- Numbers in tables and stats use tabular figures (`font-variant-numeric: tabular-nums`).

## Shape and depth

- **Concentric radii:** a card is `radius-card` (14px), anything inside it is `radius-inner` (8px), and chips are `radius-chip` (6px).
- Card edges are a 1px gradient border: brighter on top (rgba(255,255,255,.11)) and softer at the bottom (.04). On hover the edge gets brighter; the card does not move.
- Wells (`well`) are recessed areas inside cards: the editor, the detail panels, the inputs.
- Motion uses one curve, `cubic-bezier(.22,1,.36,1)`, at 200–500 ms. Progress bars grow from 0. Panels fade in and rise 6px. Nothing bounces or loops, apart from a soft pulse on "today".

## Iconography

- Line icons on a 24px grid, 1.75px stroke, round caps. They inherit text colour (`currentColor`).
- Fixed icons: star for Stardust, flame for Days in orbit, check for Solved, trophy for rank, shield for Cryo Shield, lock for locked content.
- No emoji in the interface.

## Logo

The mark is **four dots growing from left to right** (`dot-1` → `dot-4`), sitting above the word "Kodeling" in Geist 700. On hover the dots rise one after another. Use the light version on dark grounds and the dark version on light grounds (see the Logo group). Never stretch the mark, recolour it, or put it on a busy picture.

## Planets

Each sector has its own planet: Basics (green rock), Loops (blue gas giant with a ring), Strings (violet gas giant), Lists (amber gas giant with a ring), Dictionaries (rust rock), Functions (ice). They are SVG, with a procedural surface, a terminator shadow and a rim light. Planets of a locked stage are shown in greyscale at 60% opacity.

## Mission patches

Patches are embroidered space-mission badges. Each one has its own shape, a coloured merrowed edge, a stitched inner line and a small scene. Patches you have earned are in full colour. The others are greyscale, with a lock and a thin progress bar. On hover a patch tilts −4°.

## Language mark

Next to the word "Python" the interface shows the official Python logo at 16–20px, to say which language a course or an editor uses. This follows the Python Software Foundation trademark policy; the logo is never changed, recoloured or used as our own mark. Languages that are not available yet show a small mono tag (JS, C++).

## Screens (prototype)

Landing, Onboarding, Mission Control, Map (sector page), Workspace (CodeMirror 6 editor, tests, hints), Mission Complete (overlay), Leaderboard, Profile, Account, Admin (Problems, problem editor, learner preview, Curriculum, Users, Settings, Audit log).
