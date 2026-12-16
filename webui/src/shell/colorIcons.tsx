// The toolbar's window icons in Fluent's color style, for the Fluent skin (owner, 2026-12-06): the shapes of icons.tsx,
// filled with gradients. Classic keeps the one-color ones. Mock: desktop-docs/mockups/fluent-color-icons.
import { useMaskId } from './icons'

type Colors = readonly [string, string]
const SLATE: Colors = ['#8a9cb4', '#48586e']
const BLUE: Colors = ['#35c6ff', '#1667e3']
const WHITE: Colors = ['#fff', '#d6e6f7']
const ORANGE: Colors = ['#ffa63d', '#f0600f']

/** A gradient from one color to the other, between two points of the icon's own grid; straight down by default. */
function Fade(props: { id: string; colors: Colors; x1?: number; y1: number; x2?: number; y2: number }) {
  return (
    <linearGradient id={props.id} gradientUnits="userSpaceOnUse" x1={props.x1 ?? 0} y1={props.y1} x2={props.x2 ?? 0} y2={props.y2}>
      <stop offset="0" stopColor={props.colors[0]} />
      <stop offset="1" stopColor={props.colors[1]} />
    </linearGradient>
  )
}

/** The soft shadow under a part that lies over another. */
function Lift({ id }: { id: string }) {
  return (
    <filter id={id} x="-30%" y="-30%" width="160%" height="170%">
      <feDropShadow dx="0" dy="0.4" stdDeviation="0.45" floodColor="#06224d" floodOpacity="0.4" />
    </filter>
  )
}

/**
 * CarPlay's home button: a disc in the scales' blue with the rounded square cut through it, a hole as in the one-color
 * icon. Blue, not green, so it does not read as Apple's green CarPlay mark (owner, 2026-12-16).
 */
export function CarPlayColorIcon() {
  const id = useMaskId('carplay-color')
  return (
    <svg viewBox="0 0 16 16" aria-hidden="true">
      <defs>
        <Fade id={`${id}-disc`} colors={BLUE} x1={3} y1={1} x2={13} y2={15} />
        <mask id={id}>
          <rect width="16" height="16" fill="#fff" />
          <rect x="5.1" y="5.1" width="5.8" height="5.8" rx="1.6" fill="none" stroke="#000" strokeWidth="1.1" />
        </mask>
      </defs>
      <circle cx="8" cy="8" r="7.3" fill={`url(#${id}-disc)`} mask={`url(#${id})`} />
    </svg>
  )
}

/** The instrument cluster: a slate panel, two white dials over it, blue scales, and orange marks at 6 o'clock. */
export function AltScreenColorIcon() {
  const id = useMaskId('cluster-color')
  return (
    <svg className="wide" viewBox="0 0 26 16" aria-hidden="true">
      <defs>
        <Fade id={`${id}-panel`} colors={SLATE} y1={1.6} y2={14.4} />
        <Fade id={`${id}-dial`} colors={WHITE} y1={3} y2={13} />
        <Fade id={`${id}-scale`} colors={BLUE} y1={4} y2={11} />
        <Fade id={`${id}-mark`} colors={ORANGE} y1={8.6} y2={11.6} />
        <Lift id={`${id}-lift`} />
      </defs>
      <rect x="0.2" y="1.6" width="25.6" height="12.8" rx="4.2" fill={`url(#${id}-panel)`} />
      <g filter={`url(#${id}-lift)`} fill={`url(#${id}-dial)`}>
        <circle cx="6.6" cy="8" r="5" />
        <circle cx="19.4" cy="8" r="5" />
      </g>
      <path
        d="M4.05 10.55A3.6 3.6 0 1 1 10.2 8M16.85 10.55A3.6 3.6 0 1 1 23 8"
        fill="none"
        stroke={`url(#${id}-scale)`}
        strokeWidth="1.3"
        strokeLinecap="round"
      />
      <path d="M6.6 8.6v3M19.4 8.6v3" stroke={`url(#${id}-mark)`} strokeWidth="1.3" strokeLinecap="round" />
    </svg>
  )
}

/** The controls window: a slate knob with a white pointer, inside a blue scale. */
export function ControlsColorIcon() {
  const id = useMaskId('pad-color')
  return (
    <svg viewBox="0 0 16 16" aria-hidden="true">
      <defs>
        <Fade id={`${id}-scale`} colors={BLUE} x1={1} y1={8} x2={15} y2={8} />
        <Fade id={`${id}-knob`} colors={SLATE} y1={4.4} y2={13.6} />
        <Lift id={`${id}-lift`} />
      </defs>
      <path
        d="M2.7 13.4A6.9 6.9 0 1 1 13.3 13.4"
        fill="none"
        stroke={`url(#${id}-scale)`}
        strokeWidth="1.5"
        strokeLinecap="round"
      />
      <circle cx="8" cy="9" r="4.6" fill={`url(#${id}-knob)`} filter={`url(#${id}-lift)`} />
      <path d="M8 5.6V8.8" stroke="#fff" strokeWidth="1.3" strokeLinecap="round" />
    </svg>
  )
}
