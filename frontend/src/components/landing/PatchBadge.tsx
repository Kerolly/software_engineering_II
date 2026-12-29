import { useId } from 'react'
import { PATCH_ART, PATCH_SHAPES } from './patchArt'

/** The outline of a patch, scaled around its centre. */
function scaled(shape: string, factor: number) {
  return shape.replace(/^<(\w+)/, `<$1 transform="translate(50 50) scale(${factor}) translate(-50 -50)"`)
}

const STARS = [
  [22, 28, 0.9],
  [78, 24, 0.7],
  [84, 64, 0.8],
  [16, 52, 0.6],
  [70, 80, 0.6],
] as const

/**
 * One mission patch (port of the prototype's `patchSvg`): a coloured outline, a night sky with stars,
 * a small scene and a dashed stitch line. Decoration only; the name is written next to it.
 */
export function PatchBadge({ index, size = 76 }: { index: number; size?: number }) {
  const uid = useId().replace(/:/g, '')
  const art = PATCH_ART[index]
  const shape = PATCH_SHAPES[art.shape]
  const clipId = `c${uid}`
  const gradientId = `g${uid}`

  // `art.scene` and the shapes are constants from patchArt.ts (never user input).
  const markup =
    `<defs><linearGradient id="${gradientId}" x1="0" y1="0" x2="0" y2="1">` +
    `<stop offset="0" stop-color="${art.bg[0]}"/><stop offset="1" stop-color="${art.bg[1]}"/></linearGradient>` +
    `<clipPath id="${clipId}">${scaled(shape, 0.84)}</clipPath></defs>` +
    `<g fill="${art.edge}">${shape}</g>` +
    `<g fill="rgba(0,0,0,.25)">${scaled(shape, 0.88)}</g>` +
    `<g fill="url(#${gradientId})">${scaled(shape, 0.84)}</g>` +
    `<g clip-path="url(#${clipId})">` +
    STARS.map(([x, y, r]) => `<circle cx="${x}" cy="${y}" r="${r}" fill="#fff" opacity=".8"/>`).join('') +
    art.scene +
    `<path d="M0 0h100v46C70 34 30 34 0 46z" fill="#fff" opacity=".05"/></g>` +
    `<g fill="none" stroke="${art.edge}" stroke-width="1.6" stroke-dasharray="2.2 2" opacity=".9">${scaled(shape, 0.79)}</g>`

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      aria-hidden="true"
      className="block drop-shadow-[0_2px_1px_rgba(0,0,0,0.25)] drop-shadow-[0_6px_10px_rgba(5,10,25,0.25)] transition-transform duration-500 group-hover:-translate-y-[3px] group-hover:-rotate-[5deg] group-hover:scale-[1.04] motion-reduce:transition-none motion-reduce:group-hover:transform-none"
      dangerouslySetInnerHTML={{ __html: markup }}
    />
  )
}
