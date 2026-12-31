// [cx, cy, r, colour on dark, colour on light], from docs/design/assets/logo.
const DOTS = [
  [4.5, 15.5, 2.5, 'fill-[#1e3448] [[data-theme=kodeling-light]_&]:fill-[#c3d3e4]'],
  [13, 14.5, 3.5, 'fill-[#2a5a8a] [[data-theme=kodeling-light]_&]:fill-[#7ea6cf]'],
  [23.5, 13.5, 4.5, 'fill-[#3b8fd4]'],
  [36, 12.5, 5.5, 'fill-[#38bdf8] [[data-theme=kodeling-light]_&]:fill-[#0277b8]'],
] as const

/** The Kodeling logo. It is inline because its word is live text, and an `<img>` cannot use the fonts of the page. */
export function Logo({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 120 60" width="93" height="46" role="img" aria-label="Kodeling" className={className}>
      <g transform="translate(37 8)">
        {DOTS.map(([cx, cy, r, color]) => (
          <circle key={cx} cx={cx} cy={cy} r={r} className={color} />
        ))}
      </g>
      <text x="60" y="47" textAnchor="middle" className="fill-base-content text-[22px] font-bold tracking-[-0.77px]">
        Kodeling
      </text>
    </svg>
  )
}
