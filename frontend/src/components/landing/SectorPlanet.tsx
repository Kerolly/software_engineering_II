import { useId } from 'react'
import { SECTORS } from './landingData'

type PlanetLook = (typeof SECTORS)[number]['planet']

function toRgb(hex: string) {
  return [1, 3, 5].map((start) => (parseInt(hex.slice(start, start + 2), 16) / 255).toFixed(3))
}

/**
 * A planet drawn in SVG (port of the prototype's `planet()`): a coloured sphere with a noise texture,
 * a shadow on one side, a thin atmosphere and, for some sectors, a ring. It is decoration only.
 */
export function SectorPlanet({ look, size = 72 }: { look: PlanetLook; size?: number }) {
  const uid = useId().replace(/:/g, '')
  const [light, mid, dark] = look.colors
  const [r, g, b] = toRgb(dark)
  const [lr, lg, lb] = toRgb(light)
  const ring = (clipped: boolean) => (
    <g transform="rotate(-17 50 50)" clipPath={clipped ? `url(#f${uid})` : undefined}>
      <ellipse cx="50" cy="50" rx="78" ry="15" fill="none" stroke={`url(#r${uid})`} strokeWidth="7" opacity=".7" />
      <ellipse cx="50" cy="50" rx="68" ry="12.5" fill="none" stroke={light} strokeWidth="1.2" opacity=".35" />
      <ellipse cx="50" cy="50" rx="85" ry="16.5" fill="none" stroke={mid} strokeWidth="1.5" opacity=".3" />
    </g>
  )
  const fine = look.frequency
    .split(' ')
    .map((value) => Number(value) * 2.2)
    .join(' ')

  return (
    <svg width={size} height={size} viewBox="0 0 100 100" aria-hidden="true" style={{ overflow: 'visible' }}>
      <defs>
        <radialGradient id={`b${uid}`} cx="36%" cy="32%" r="78%">
          <stop offset="0" stopColor={light} />
          <stop offset=".45" stopColor={mid} />
          <stop offset="1" stopColor={dark} />
        </radialGradient>
        <radialGradient id={`s${uid}`} cx="30%" cy="27%" r="88%">
          <stop offset="0" stopColor="#fff" stopOpacity=".18" />
          <stop offset=".38" stopColor="#000" stopOpacity="0" />
          <stop offset=".7" stopColor="#000" stopOpacity=".45" />
          <stop offset="1" stopColor="#000" stopOpacity=".86" />
        </radialGradient>
        <radialGradient id={`a${uid}`} cx="50%" cy="50%" r="50%">
          <stop offset=".86" stopColor={light} stopOpacity="0" />
          <stop offset=".97" stopColor={light} stopOpacity=".28" />
          <stop offset="1" stopColor={light} stopOpacity="0" />
        </radialGradient>
        <linearGradient id={`r${uid}`} x1="0" x2="1">
          <stop offset="0" stopColor={mid} stopOpacity=".2" />
          <stop offset=".3" stopColor={light} stopOpacity=".9" />
          <stop offset=".7" stopColor={mid} stopOpacity=".8" />
          <stop offset="1" stopColor={dark} stopOpacity=".3" />
        </linearGradient>
        <clipPath id={`c${uid}`}>
          <circle cx="50" cy="50" r="44" />
        </clipPath>
        <clipPath id={`f${uid}`}>
          <rect x="-60" y="50" width="220" height="80" />
        </clipPath>
        <filter id={`t${uid}`} x="0" y="0" width="1" height="1">
          <feTurbulence type="fractalNoise" baseFrequency={look.frequency} numOctaves={look.rock ? 5 : 4} seed={look.seed} />
          <feColorMatrix
            type="matrix"
            values={`0 0 0 0 ${r} 0 0 0 0 ${g} 0 0 0 0 ${b} ${look.rock ? '2.2 0 0 0 -0.95' : '1.9 0 0 0 -0.62'}`}
          />
        </filter>
        <filter id={`u${uid}`} x="0" y="0" width="1" height="1">
          <feTurbulence
            type="fractalNoise"
            baseFrequency={look.rock ? '0.16' : fine}
            numOctaves={look.rock ? 2 : 3}
            seed={look.seed + (look.rock ? 4 : 9)}
          />
          <feColorMatrix
            type="matrix"
            values={`0 0 0 0 ${lr} 0 0 0 0 ${lg} 0 0 0 0 ${lb} ${look.rock ? '2.4 0 0 0 -1.25' : '1.6 0 0 0 -0.72'}`}
          />
        </filter>
      </defs>
      {look.ring && ring(false)}
      <g clipPath={`url(#c${uid})`}>
        <circle cx="50" cy="50" r="44" fill={`url(#b${uid})`} />
        <rect x="0" y="0" width="100" height="100" filter={`url(#t${uid})`} opacity=".9" />
        <rect x="0" y="0" width="100" height="100" filter={`url(#u${uid})`} opacity=".55" />
        <circle cx="50" cy="50" r="44" fill={`url(#s${uid})`} />
      </g>
      <circle cx="50" cy="50" r="46" fill={`url(#a${uid})`} />
      {look.ring && ring(true)}
    </svg>
  )
}
