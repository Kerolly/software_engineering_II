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
