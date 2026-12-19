// Marks on a change that waits: a power sign for a restart, ⟳ for the next connection.
// A restart's mark never looks like ⟳ or Reconnect's sign, or users press Reconnect and nothing applies.

/** The power sign: a ring open at the top with a stroke down into it. */
export function RestartIcon() {
  return (
    <svg viewBox="0 0 16 16" aria-hidden="true">
      {/* 1.2 matches the stroke of the UI font's ⟳ beside it */}
      <g fill="none" stroke="currentColor" strokeWidth="1.2" strokeLinecap="round">
        <path d="M4.9 4.1a5.4 5.4 0 1 0 6.2 0" />
        <path d="M8 1.8v5.6" />
      </g>
    </svg>
  )
}

/** A mark that a change waits for a restart or a reconnect. */
export function PendingMark(props: { what: 'restart' | 'reconnect'; label: string; title?: string; className: string }) {
  return (
    <span
      className={props.className}
      role="img"
      aria-label={props.label}
      title={props.title ?? props.label}
      data-testid={`${props.what}-mark`}
    >
      {props.what === 'restart' ? <RestartIcon /> : '⟳'}
    </span>
  )
}
