// Icons taken as they are from Lucide (https://lucide.dev, ISC, notices/Lucide-ISC.txt).
import type { ReactNode } from 'react'

/**
 * Lucide's icons as the app draws them: a stroke in the text's color, [line] wide on their 24-pixel grid; [zoom] draws
 * one that much larger about its middle, its line kept; [glyph] names an icon that changes with a state (play or
 * pause), so the page and its tests can tell which shows.
 */
export function Lucide({
  children,
  zoom = 1,
  line = 2,
  glyph,
}: {
  children: ReactNode
  zoom?: number
  line?: number
  glyph?: string
}) {
  const side = 24 / zoom
  return (
    <svg
      data-glyph={glyph}
      viewBox={`${12 - side / 2} ${12 - side / 2} ${side} ${side}`}
      fill="none"
      stroke="currentColor"
      strokeWidth={line / zoom}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {children}
    </svg>
  )
}

/** Lucide's copy: Copy a profile on the Input page. */
export function CopyIcon() {
  return (
    <Lucide>
      <rect width="14" height="14" x="8" y="8" rx="2" ry="2" />
      <path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2" />
    </Lucide>
  )
}

/** Lucide's lock: another app's profile kept to fewer keys, and a key that cannot be moved or removed. */
export function LockIcon() {
  return (
    <Lucide>
      <rect width="18" height="11" x="3" y="11" rx="2" ry="2" />
      <path d="M7 11V7a5 5 0 0 1 10 0v4" />
    </Lucide>
  )
}

/** Lucide's pencil: Rename a profile, and a button that opens something done for a change. */
export function PencilIcon() {
  return (
    <Lucide>
      <path d="M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z" />
      <path d="m15 5 4 4" />
    </Lucide>
  )
}

/** Lucide's trash-2: Delete a profile. */
export function TrashIcon() {
  return (
    <Lucide>
      <path d="M10 11v6" />
      <path d="M14 11v6" />
      <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6" />
      <path d="M3 6h18" />
      <path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" />
    </Lucide>
  )
}

/** Lucide's eraser: Clear all on the Keyboard page. */
export function EraserIcon() {
  return (
    <Lucide>
      <path d="M21 21H8a2 2 0 0 1-1.42-.587l-3.994-3.999a2 2 0 0 1 0-2.828l10-10a2 2 0 0 1 2.829 0l5.999 6a2 2 0 0 1 0 2.828L12.834 21" />
      <path d="m5.082 11.09 8.828 8.828" />
    </Lucide>
  )
}
