import { SECTORS } from '../components/landing/landingData'

/** The planet of a sector: the six of the landing page, in order. A seventh sector starts over. */
export function planetFor(position: number) {
  return SECTORS[(Math.max(position, 1) - 1) % SECTORS.length].planet
}
