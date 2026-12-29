import { RANKS } from './landingData'

/** Which rung the sample learner is on, and how far along the whole ladder (0 to 1) the line should be filled. */
export function ladderPosition(stardust: number) {
  let current = 0
  RANKS.forEach((rank, index) => {
    if (stardust >= rank.stardust) current = index
  })
  const next = RANKS[current + 1]
  const part = next ? (stardust - RANKS[current].stardust) / (next.stardust - RANKS[current].stardust) : 0
  return { current, progress: (current + part) / (RANKS.length - 1) }
}
