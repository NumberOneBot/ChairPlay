// The device before an input's name on the Input page: a gamepad or a wheel (none for the keyboard). From the mock.
export function PadIcon() {
  return (
    <svg className="device" viewBox="0 0 14 10" aria-hidden="true">
      <path
        d="M3.6 1.2h6.8a2.6 2.6 0 0 1 2.5 1.9l.9 3.6a1.6 1.6 0 0 1-2.7 1.5L9.6 6.6H4.4L3 8.2A1.6 1.6 0 0 1 .3 6.7l.9-3.6a2.6 2.6 0 0 1 2.4-1.9Z"
        fill="currentColor"
      />
    </svg>
  )
}

export function WheelIcon() {
  return (
    <svg className="device" viewBox="0 0 14 10" aria-hidden="true">
      <circle cx="7" cy="5" r="4.2" fill="none" stroke="currentColor" strokeWidth="1.4" />
      <circle cx="7" cy="5" r="1.2" fill="currentColor" />
      <path d="M2.9 4.3 5.9 5M11.1 4.3 8.1 5M7 6.2v3" stroke="currentColor" strokeWidth="1.3" />
    </svg>
  )
}
