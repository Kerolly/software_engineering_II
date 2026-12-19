// Text and sample data shown on the landing page. The words and numbers follow the prototype and
// docs/design/design-system/data.md; the app does not read them from the API (the landing is public).

export const STORY_STEPS = [
  {
    title: 'Read the brief.',
    text: 'Every mission is one clear problem, with examples and the exact tests your code has to pass. Nothing hidden.',
  },
  {
    title: 'Write real Python.',
    text: 'A proper editor with Python 3.12, running locally through Pyodide. No installs, no waiting on a server.',
  },
  {
    title: 'Watch it pass.',
    text: 'Each test reports back the moment it runs. Pass them all and the mission is yours, along with the Stardust.',
  },
] as const

/** The mission shown in the "How it works" picture. */
export const STORY_MISSION = {
  difficulty: 'Easy',
  stardust: 10,
  title: 'Sum of even numbers',
  /** The statement, split around the inline code. */
  statement: ['Return the sum of the even numbers in ', 'numbers', '.'],
} as const

export const STORY_TESTS = [
  'solve([1, 2, 3, 4]) == 6',
  'solve([]) == 0',
  'solve([1, 3, 5]) == 0',
  'solve([-2, -4, 3]) == -6',
] as const

export const STORY_SOLUTION = [
  'def solve(numbers):',
  '    total = 0',
  '    for number in numbers:',
  '        if number % 2 == 0:',
  '            total += number',
  '    return total',
].join('\n')

/** The six sectors of Stage 1 (docs/design/design-system/data.md). `colors` are the light, mid and dark tones of the planet. */
export const SECTORS = [
  {
    number: '01',
    name: 'Basics',
    glyph: 'x = 1',
    description: 'Variables, conditions and your first decisions: even or odd, leap years, letter grades.',
    missions: 5,
    dark: false,
    planet: { colors: ['#d8e6dc', '#7ea08e', '#2a4237'], seed: 3, frequency: '0.07', rock: true, ring: false },
  },
  {
    number: '02',
    name: 'Loops',
    glyph: 'for',
    description: 'Repeat work with for and while: running totals, counting digits, the Collatz walk.',
    missions: 4,
    dark: true,
    planet: { colors: ['#e3f1f8', '#6fa3c4', '#173450'], seed: 8, frequency: '0.006 0.11', rock: false, ring: true },
  },
  {
    number: '03',
    name: 'Strings',
    glyph: '"abc"',
    description: 'Reverse, count and compress text, then check palindromes and balanced brackets.',
    missions: 5,
    dark: false,
    planet: { colors: ['#ece4f7', '#957ac9', '#2d2050'], seed: 5, frequency: '0.005 0.09', rock: false, ring: false },
  },
  {
    number: '04',
    name: 'Lists',
    glyph: '[ ]',
    description: 'Count, deduplicate and find the second largest, then walk a matrix in a spiral.',
    missions: 4,
    dark: false,
    planet: { colors: ['#f6e8cc', '#c79b62', '#4b3016'], seed: 11, frequency: '0.004 0.12', rock: false, ring: true },
  },
  {
    number: '05',
    name: 'Dictionaries',
    glyph: '{ }',
    description: 'Count letters, invert mappings, find the most frequent word and group anagrams.',
    missions: 4,
    dark: true,
    planet: { colors: ['#f2d2c2', '#b8705a', '#3f1d14'], seed: 2, frequency: '0.05', rock: true, ring: false },
  },
  {
    number: '06',
    name: 'Functions',
    glyph: 'def',
    description: 'Primes, Fibonacci and flattening nested lists with clean, reusable functions.',
    missions: 3,
    dark: false,
    planet: { colors: ['#f4f9fc', '#b3cfdf', '#2f4b5c'], seed: 7, frequency: '0.02 0.05', rock: false, ring: false },
  },
] as const

/** The path ahead, under the sectors. Only Stage 1 is open. */
export const STAGES = [
  { label: 'Stage 1', name: 'Foundations', note: '6 sectors · 25 missions · open now', open: true },
  { label: 'Stage 2', name: 'Core Python', note: 'Files, errors, classes, modules', open: false },
  { label: 'Stage 3', name: 'Algorithms', note: 'Searching, sorting, recursion', open: false },
] as const

export const LANGUAGES = [
  { name: 'Python', available: true },
  { name: 'JavaScript', available: false },
  { name: 'C++', available: false },
] as const

/** The ranks and the Stardust needed for each (docs/design/gamification.md). */
export const RANKS = [
  { name: 'Cadet', stardust: 0 },
  { name: 'Pilot', stardust: 30 },
  { name: 'Navigator', stardust: 80 },
  { name: 'Engineer', stardust: 150 },
  { name: 'Captain', stardust: 250 },
  { name: 'Commander', stardust: 400 },
] as const

/** The example learner shown on the ladder: 90 Stardust makes a Navigator. */
export const SAMPLE_STARDUST = 90

export const PATCHES = [
  'First Launch',
  'Cadet Training',
  'In Orbit',
  'Sharpshooter',
  'Beyond the Belt',
  'Mission Complete',
] as const

/** "Press Run. See the answer.": the four reasons shown next to the big "0 ms". */
export const MOMENTUM_REASONS = [
  {
    icon: 'cpu',
    title: 'Fair by design',
    text: 'Run checks your code right in the page. Submit is checked again on our server, so every bit of Stardust is earned.',
  },
  {
    icon: 'check',
    title: 'Tests that explain',
    text: 'See the input, what you returned and what was expected, test by test.',
  },
  {
    icon: 'flame',
    title: 'A streak worth keeping',
    text: 'Solve one mission a day. A Cryo Shield covers you when a day gets away from you.',
  },
  {
    icon: 'bulb',
    title: 'Hints, at a price',
    text: 'Three hints per mission, each one costs a quarter of the Stardust. Stuck is allowed.',
  },
] as const
