// The controls window's icons, in the button's text colour: Lucide's (lucide-static 1.94.0), and the knob's turns ours.
import type { ReactNode } from 'react'
import { Lucide } from './shell/lucideIcons'

/**
 * Lucide's icons are drawn at a zoom of their grid, so each stands about 13 px of a 16 px box (owner, 2026-12-19); its
 * line stays 2.4 on 24, a tenth of the box: 1.6 px in 16.
 */
const LUCIDE_LINE = 2.4
const ZOOM = 0.86

/** [glyph] names an icon that changes with the state (play or pause), so the page and its tests can tell which shows. */
function Icon({ children, glyph }: { children: ReactNode; glyph?: string }) {
  return (
    <Lucide zoom={ZOOM} line={LUCIDE_LINE} glyph={glyph}>
      {children}
    </Lucide>
  )
}

/** The knob's turns, ours on a 16 grid, in Lucide's line: 1.6 on 16 is its 2.4 on 24, so as wide in the same box. */
function Turn({ d }: { d: string }) {
  return (
    <svg
      viewBox="0 0 16 16"
      fill="none"
      stroke="currentColor"
      strokeWidth={1.6}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={d} />
    </svg>
  )
}

export const icons = {
  // A car's NAV, MEDIA and PHONE keys (owner, 2026-12-19): Lucide's navigation, music and phone
  maps: (
    <Lucide zoom={0.9} line={LUCIDE_LINE}>
      <path d="M10.03 15.76a3 3 0 0 0-1.8-1.8l-5.71-2.08a1 1 0 0 1 .1-1.8l17-7a1 1 0 0 1 1.3 1.3l-7 17a1 1 0 0 1-1.86-.04z" />
    </Lucide>
  ),
  media: (
    <Icon>
      <path d="M21 16V3a1 1 0 0 0-1.28-.96l-10 2.917a1 1 0 0 0-.72.96V19" />
      <circle cx="18" cy="16" r="3" />
      <circle cx="6" cy="19" r="3" />
    </Icon>
  ),
  phone: (
    <Icon>
      <path d="M13.832 16.568a1 1 0 0 0 1.213-.303l.355-.465A2 2 0 0 1 17 15h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2A18 18 0 0 1 2 4a2 2 0 0 1 2-2h3a2 2 0 0 1 2 2v3a2 2 0 0 1-.8 1.6l-.468.351a1 1 0 0 0-.292 1.233 14 14 0 0 0 6.392 6.384" />
    </Icon>
  ),
  up: (
    <Icon>
      <path d="m18 15-6-6-6 6" />
    </Icon>
  ),
  down: (
    <Icon>
      <path d="m6 9 6 6 6-6" />
    </Icon>
  ),
  left: (
    <Icon>
      <path d="m15 18-6-6 6-6" />
    </Icon>
  ),
  right: (
    <Icon>
      <path d="m9 18 6-6-6-6" />
    </Icon>
  ),
  // A turn: a short arc with its head, not a full circle; the wings turn it along the bezel
  turnBack: <Turn d="M13 11Q11.5 4.5 4 5.6M6.4 3L3.6 5.7l3.3 2.1" />,
  turnForward: <Turn d="M3 11Q4.5 4.5 12 5.6M9.6 3l2.8 2.7-3.3 2.1" />,
  back: (
    <Icon>
      <path d="M9 14 4 9l5-5" />
      <path d="M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5 5.5 5.5 0 0 1-5.5 5.5H11" />
    </Icon>
  ),
  home: (
    <Icon>
      <path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8" />
      <path d="M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z" />
    </Icon>
  ),
  siri: (
    <Icon>
      <path d="M12 19v3" />
      <path d="M19 10v2a7 7 0 0 1-14 0v-2" />
      <rect x="9" y="2" width="6" height="13" rx="3" />
    </Icon>
  ),
  previous: (
    <Icon>
      <path d="M17.971 4.285A2 2 0 0 1 21 6v12a2 2 0 0 1-3.029 1.715l-9.997-5.998a2 2 0 0 1-.003-3.432z" />
      <path d="M3 20V4" />
    </Icon>
  ),
  // What a press does: play while the iPhone is paused or stopped, pause while it plays.
  play: (
    <Icon glyph="play">
      <path d="M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z" />
    </Icon>
  ),
  pause: (
    <Icon glyph="pause">
      <rect x="14" y="3" width="5" height="18" rx="1" />
      <rect x="5" y="3" width="5" height="18" rx="1" />
    </Icon>
  ),
  next: (
    <Icon>
      <path d="M21 4v16" />
      <path d="M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z" />
    </Icon>
  ),
  // The volume keys: Lucide's plain speaker (volume) with a minus or a plus where volume-x has its cross, as the
  // window drew them before Lucide (owner, 2026-12-19); the plus one path, so its crossing is not lit twice
  volumeDown: (
    <Icon>
      <path d="M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z" />
      <path d="M16.5 12h5" />
    </Icon>
  ),
  mute: (
    <Icon>
      <path d="M11 4.702a.7.7 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.7.7 0 0 0 11 19.298z" />
      <path d="m16.5 14.5 5-5" />
      <path d="m16.5 9.5 5 5" />
    </Icon>
  ),
  volumeUp: (
    <Icon>
      <path d="M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z" />
      <path d="M16.5 12h5M19 9.5v5" />
    </Icon>
  ),
  answer: (
    <Icon>
      <path d="M13.832 16.568a1 1 0 0 0 1.213-.303l.355-.465A2 2 0 0 1 17 15h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2A18 18 0 0 1 2 4a2 2 0 0 1 2-2h3a2 2 0 0 1 2 2v3a2 2 0 0 1-.8 1.6l-.468.351a1 1 0 0 0-.292 1.233 14 14 0 0 0 6.392 6.384" />
    </Icon>
  ),
  // Answer's handset laid down, as a phone's end-call key shows it, instead of Lucide's crossed one (owner, 2026-12-19)
  end: (
    <Icon>
      <path transform="rotate(135 12 12)" d="M13.832 16.568a1 1 0 0 0 1.213-.303l.355-.465A2 2 0 0 1 17 15h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2A18 18 0 0 1 2 4a2 2 0 0 1 2-2h3a2 2 0 0 1 2 2v3a2 2 0 0 1-.8 1.6l-.468.351a1 1 0 0 0-.292 1.233 14 14 0 0 0 6.392 6.384" />
    </Icon>
  ),
  // Lucide's plus as one path: two crossed at their middle in Fluent's see-through disabled colour (36 %) lit it twice
  zoomIn: (
    <Icon>
      <path d="M5 12h14M12 5v14" />
    </Icon>
  ),
  zoomOut: (
    <Icon>
      <path d="M5 12h14" />
    </Icon>
  ),
}
