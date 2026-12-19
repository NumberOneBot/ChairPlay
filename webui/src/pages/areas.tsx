import type { Choice } from '../shell/controls'

/**
 * A preset's icon: an 8:3 frame with the part from eighth [from], [eighths] long, filled.
 * It shows where a view area lies and the room it leaves for dials.
 */
export function areaIcon(from: number, eighths: number) {
  const cuts = [from, from + eighths].filter((cut) => cut > 0 && cut < 8)
  return (
    <svg className="area-icon" viewBox="0 0 32 12" aria-hidden="true">
      <rect className="part" x={from * 4} y="0" width={eighths * 4} height="12" />
      <rect className="frame" x="0.5" y="0.5" width="31" height="11" />
      {cuts.map((cut) => (
        <line key={cut} x1={cut * 4} y1="0" x2={cut * 4} y2="12" />
      ))}
    </svg>
  )
}

/**
 * The preset parts of the AltScreen's frame, as AreaPreset (AltscreenAreas.kt) names them.
 *
 * Laid out three a row as they lie: fives, halves, then threes, each left, middle, and right.
 * Each has its first eighth and its length in eighths.
 * The whole frame is Full screen, a choice of its own beside Preset and Custom.
 */
export const AREA_PRESETS = [
  ['left5', 'Left 5/8', 'Five eighths at the left, beside a dial', 0, 5],
  ['center5', 'Center 5/8', 'Five eighths in the middle, between two dials', 1.5, 5],
  ['right5', 'Right 5/8', 'Five eighths at the right, beside a dial', 3, 5],
  ['left4', 'Left 4/8', 'The left half', 0, 4],
  ['center4', 'Center 4/8', 'The middle half, between two dials', 2, 4],
  ['right4', 'Right 4/8', 'The right half', 4, 4],
  ['left3', 'Left 3/8', 'Three eighths at the left, as a side panel', 0, 3],
  ['center3', 'Center 3/8', 'Three eighths in the middle, between two dials', 2.5, 3],
  ['right3', 'Right 3/8', 'Three eighths at the right, as a side panel', 5, 3],
] as const

/** The parts as choices, each with its picture. */
export const AREA_CHOICES: readonly Choice[] = AREA_PRESETS.map(([key, label, title, from, eighths]) => [
  key,
  label,
  title,
  areaIcon(from, eighths),
])
