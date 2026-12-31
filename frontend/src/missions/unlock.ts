/** The messages of the API that say what unlocks a mission, in Romanian. Any other text is returned as it is. */
export function translateUnlock(message: string, language: 'en' | 'ro', t: (english: string) => string): string {
  if (language !== 'ro') return message

  const difficulty = /^Solve (\d+) more (Easy|Medium) problems? to unlock\.$/.exec(message)
  if (difficulty) {
    const count = Number(difficulty[1])
    const easy = difficulty[2] === 'Easy'
    const noun = count === 1 ? 'problemă' : 'probleme'
    const kind = easy ? (count === 1 ? 'ușoară' : 'ușoare') : count === 1 ? 'medie' : 'medii'
    return `Rezolvă încă ${count} ${noun} ${kind} ca să deblochezi.`
  }

  const stage = /^Solve (\d+) more problems? in (.+) to unlock\.$/.exec(message)
  if (stage) {
    const count = Number(stage[1])
    return `Rezolvă încă ${count} ${count === 1 ? 'problemă' : 'probleme'} în ${t(stage[2])} ca să deblochezi.`
  }

  const first = /^Unlock (.+) first\.$/.exec(message)
  if (first) return `Deblochează mai întâi ${t(first[1])}.`

  return message
}
