// The controls window's icons, drawn on a 16-pixel grid in the button's text colour.
import type { ReactNode } from 'react'

/**
 * [glyph] names an icon that changes with the state (play or pause), so the page and its tests can tell which shows;
 * [zoom] draws it that much larger about its middle (its lines then given at 1.6 / zoom to stay 1.6).
 */
function Icon({ children, glyph, zoom = 1 }: { children: ReactNode; glyph?: string; zoom?: number }) {
  const side = 16 / zoom
  return (
    <svg viewBox={`${8 - side / 2} ${8 - side / 2} ${side} ${side}`} aria-hidden="true" data-glyph={glyph}>
      {children}
    </svg>
  )
}

/**
 * Lucide's icons (lucide-static 1.94.0, ISC, notices/Lucide-ISC.txt) on their 24-pixel grid at [zoom] of it, so each
 * stands about 13 px of 16 as these icons (owner, 2026-12-19), their line as these icons' 1.6 on 16.
 */
function Lucide({ children, zoom }: { children: ReactNode; zoom: number }) {
  const side = 24 / zoom
  return (
    <svg viewBox={`${12 - side / 2} ${12 - side / 2} ${side} ${side}`} aria-hidden="true" fill="none" stroke="currentColor" strokeWidth={2.4 / zoom} strokeLinecap="round" strokeLinejoin="round">
      {children}
    </svg>
  )
}

const line = {
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 1.6,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
} as const

// The volume keys' icons 10 % larger, as tall as the media keys' over them (owner, 2026-12-19)
const LOUD = 1.1
const loudLine = { ...line, strokeWidth: 1.6 / LOUD }

export const icons = {
  // A car's NAV, MEDIA and PHONE keys (owner, 2026-12-19): Lucide's navigation, music and phone
  maps: (
    <Lucide zoom={0.9}>
      <path d="M10.03 15.76a3 3 0 0 0-1.8-1.8l-5.71-2.08a1 1 0 0 1 .1-1.8l17-7a1 1 0 0 1 1.3 1.3l-7 17a1 1 0 0 1-1.86-.04z" />
    </Lucide>
  ),
  media: (
    <Lucide zoom={0.86}>
      <path d="M21 16V3a1 1 0 0 0-1.28-.96l-10 2.917a1 1 0 0 0-.72.96V19" />
      <circle cx="18" cy="16" r="3" />
      <circle cx="6" cy="19" r="3" />
    </Lucide>
  ),
  phone: (
    <Lucide zoom={0.86}>
      <path d="M13.832 16.568a1 1 0 0 0 1.213-.303l.355-.465A2 2 0 0 1 17 15h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2A18 18 0 0 1 2 4a2 2 0 0 1 2-2h3a2 2 0 0 1 2 2v3a2 2 0 0 1-.8 1.6l-.468.351a1 1 0 0 0-.292 1.233 14 14 0 0 0 6.392 6.384" />
    </Lucide>
  ),
  up: (
    <Icon>
      <path d="M4 10l4-4 4 4" {...line} />
    </Icon>
  ),
  down: (
    <Icon>
      <path d="M4 6l4 4 4-4" {...line} />
    </Icon>
  ),
  left: (
    <Icon>
      <path d="M10 4L6 8l4 4" {...line} />
    </Icon>
  ),
  right: (
    <Icon>
      <path d="M6 4l4 4-4 4" {...line} />
    </Icon>
  ),
  // A turn: a short arc with its head, not a full circle; the wings turn it along the bezel
  turnBack: (
    <Icon>
      <path d="M13 11Q11.5 4.5 4 5.6M6.4 3L3.6 5.7l3.3 2.1" {...line} strokeWidth={1.5} />
    </Icon>
  ),
  turnForward: (
    <Icon>
      <path d="M3 11Q4.5 4.5 12 5.6M9.6 3l2.8 2.7-3.3 2.1" {...line} strokeWidth={1.5} />
    </Icon>
  ),
  back: (
    <Icon>
      <path d="M6 4L2 8l4 4M2 8h9a3 3 0 0 1 0 6H9" {...line} strokeWidth={1.5} />
    </Icon>
  ),
  home: (
    <Icon>
      <path d="M2.5 7.5L8 3l5.5 4.5V13h-4V9.5h-3V13h-4z" {...line} strokeWidth={1.4} />
    </Icon>
  ),
  siri: (
    <Icon>
      <rect x="6" y="2" width="4" height="8" rx="2" {...line} strokeWidth={1.4} />
      <path d="M3.5 8a4.5 4.5 0 0 0 9 0M8 12.5V14" {...line} strokeWidth={1.4} />
    </Icon>
  ),
  previous: (
    <Icon>
      <path
        d="M3 3v10M13 3L5 8l8 5z"
        fill="currentColor"
        stroke="currentColor"
        strokeWidth={1.2}
        strokeLinejoin="round"
      />
    </Icon>
  ),
  // What a press does: play while the iPhone is paused or stopped, pause while it plays.
  play: (
    <Icon glyph="play">
      <path d="M4.5 2.5l9 5.5-9 5.5z" fill="currentColor" />
    </Icon>
  ),
  pause: (
    <Icon glyph="pause">
      <path d="M5 3v10M11 3v10" stroke="currentColor" strokeWidth={2.4} />
    </Icon>
  ),
  next: (
    <Icon>
      <path
        d="M13 3v10M3 3l8 5-8 5z"
        fill="currentColor"
        stroke="currentColor"
        strokeWidth={1.2}
        strokeLinejoin="round"
      />
    </Icon>
  ),
  volumeDown: (
    <Icon zoom={LOUD}>
      <path d="M1.5 6h2.6L7.5 3v10L4.1 10H1.5z" fill="currentColor" />
      <path d="M10 8h4.5" {...loudLine} />
    </Icon>
  ),
  mute: (
    <Icon zoom={LOUD}>
      <path d="M1.5 6h2.6L7.5 3v10L4.1 10H1.5z" fill="currentColor" />
      <path d="M10 5.8l4.4 4.4M14.4 5.8L10 10.2" {...loudLine} />
    </Icon>
  ),
  volumeUp: (
    <Icon zoom={LOUD}>
      <path d="M1.5 6h2.6L7.5 3v10L4.1 10H1.5z" fill="currentColor" />
      <path d="M10 8h4.5M12.25 5.75v4.5" {...loudLine} />
    </Icon>
  ),
  answer: (
    <Icon>
      <path d="M4 2.5l2 3-1.3 1.3a7 7 0 0 0 4.5 4.5L10.5 10l3 2-1 2.2C7 14 2 9 1.8 3.5z" fill="currentColor" />
    </Icon>
  ),
  end: (
    <Icon>
      <path d="M1.5 9.5C5 6 11 6 14.5 9.5l-1.8 2-2.4-1.2V8.6a8 8 0 0 0-4.6 0v1.7l-2.4 1.2z" fill="currentColor" />
    </Icon>
  ),
  zoomIn: (
    <Icon>
      <path d="M3 8h10M8 3v10" {...line} strokeWidth={1.8} />
    </Icon>
  ),
  zoomOut: (
    <Icon>
      <path d="M3 8h10" {...line} strokeWidth={1.8} />
    </Icon>
  ),
}
