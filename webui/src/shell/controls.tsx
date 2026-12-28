// Building blocks of the settings pages: rows, group headers, choices, sliders, switches, and messages.
// Text and number fields are in fields.tsx.
import { useEffect, useState, type CSSProperties, type ReactNode } from 'react'

/** A group's header: its name in bold capitals, and a note at its right end. */
export function Group({ title, note, noteTestId, id }: { title: string; note?: string; noteTestId?: string; id?: string }) {
  return (
    <h3 className="grp" id={id}>
      {title}
      {note && <span data-testid={noteTestId}>{note}</span>}
    </h3>
  )
}

/** One line of the property grid: the label right-aligned in its column, the controls beside it. */
export function Row(props: {
  label?: string
  htmlFor?: string
  title?: string
  className?: string
  children: ReactNode
}) {
  return (
    <div className={`row ${props.className ?? ''}`} title={props.title}>
      <label htmlFor={props.htmlFor}>{props.label}</label>
      <div className="ctl">{props.children}</div>
    </div>
  )
}

/** One choice of a segmented group; the title is its tooltip, the icon goes before the text. */
export type Choice = readonly [value: string, text: string, title?: string, icon?: ReactNode]

/**
 * A row of choice plates with the chosen one lit, faded in a disabled group.
 *
 * The width follows the count, so every group on every page sizes by one rule:
 *  - 2–3 choices: equal plates;
 *  - 4–5 ("wide"): the length of a row's controls, four or five plates where the page has room;
 *  - 6+ ("rows"): two rows of ordinary plates, [columns] to a row.
 * [className] replaces that for one-off groups: "half" for short figures, "rows view-areas", "rows cities".
 */
export function Segmented(props: {
  label: string
  value: string
  options: readonly Choice[]
  onChange: (value: string) => void
  disabled?: boolean
  className?: string
  columns?: number
  /** Each choice's data-testid is this and its value: `${testId}-${value}`. */
  testId?: string
}) {
  const columns = props.columns ?? Math.ceil(props.options.length / 2)
  return (
    <span
      className={`seg ${props.className ?? sizeClass(props.options.length)}`}
      data-items={props.options.length}
      data-columns={columns}
      style={props.options.length >= 6 ? ({ '--columns': columns } as CSSProperties) : undefined}
      role="radiogroup"
      aria-label={props.label}
    >
      {props.options.map(([value, text, title, icon]) => {
        const chosen = value === props.value
        return (
          <button
            key={value}
            type="button"
            role="radio"
            aria-checked={chosen}
            className={chosen ? 'on' : ''}
            title={title}
            disabled={props.disabled}
            data-testid={props.testId && `${props.testId}-${value}`}
            onClick={() => {
              if (!chosen) props.onChange(value)
            }}
          >
            {icon}
            {text}
          </button>
        )
      })}
    </span>
  )
}

/** The width rule above, by the count of choices. */
function sizeClass(count: number): string {
  if (count >= 6) return 'rows'
  if (count >= 4) return 'wide'
  return ''
}

/**
 * A level slider styled like a segmented group, with the level shown beside it.
 *
 * [onChange] gets every move, for live levels such as the volume. [onRelease] gets the final level, for a setting saved once.
 * [idle] replaces the shown level while not dragged, for a muted level.
 * The slider keeps the dragged level until [value] catches up, so the app's answers to earlier steps never make it jump.
 * If the app settles on another value, the slider follows it after a second.
 */
export function Slider(props: {
  label: string
  value: number
  onChange?: (value: number) => void
  onRelease?: (value: number) => void
  idle?: string
  step?: number
  min?: number
  max?: number
  marks?: number
  format?: (value: number) => string
  testId?: string
  disabled?: boolean
}) {
  const [dragged, setDragged] = useState<number | null>(null)
  // True from the first move until pointer up, key up, or blur.
  const [held, setHeld] = useState(false)
  const value = dragged ?? props.value
  const letGo = () => {
    if (!held) return
    setHeld(false)
    if (dragged !== null) props.onRelease?.(dragged)
  }
  useEffect(() => {
    if (held || dragged === null) return
    if (props.value === dragged) {
      setDragged(null)
      return
    }
    const giveUp = setTimeout(() => setDragged(null), 1000)
    return () => clearTimeout(giveUp)
  }, [held, dragged, props.value])
  const idle = dragged === null ? props.idle : undefined
  const min = props.min ?? 0
  const max = props.max ?? 100
  return (
    <>
      <input
        type="range"
        className="slider"
        aria-label={props.label}
        data-testid={props.testId}
        disabled={props.disabled}
        min={min}
        max={max}
        step={props.step ?? 1}
        value={value}
        style={{ '--level': `${((value - min) / (max - min)) * 100}%`, '--marks': props.marks ?? 20 } as CSSProperties}
        onChange={(event) => {
          const level = Number(event.target.value)
          setDragged(level)
          setHeld(true)
          props.onChange?.(level)
        }}
        onPointerUp={letGo}
        onKeyUp={letGo}
        onBlur={letGo}
      />
      <span className={`level ${idle ? 'idle' : ''}`}>{idle ?? props.format?.(value) ?? `${value}%`}</span>
    </>
  )
}

/**
 * An on/off setting that applies at once: a checkbox drawn and announced as a switch.
 *
 * Its text goes to its right, or, without [label], is its row's own label, tied to it by [id].
 */
export function Switch(props: {
  label?: string
  id?: string
  checked: boolean
  onChange: (checked: boolean) => void
  disabled?: boolean
  testId?: string
}) {
  return (
    <label className="chk">
      <input
        type="checkbox"
        role="switch"
        id={props.id}
        data-testid={props.testId}
        checked={props.checked}
        disabled={props.disabled}
        onChange={(event) => props.onChange(event.target.checked)}
      />
      {props.label}
    </label>
  )
}

/**
 * A notice on a page: the problem in its tone's color, then the cause and what to do.
 *
 * [at] shows an error's time at the right. [children] go on the grid below: a field with its button, or a line of actions.
 */
export function Message(props: {
  tone: 'bad' | 'warn' | 'info'
  head: ReactNode
  text: ReactNode
  at?: string
  title?: string
  children?: ReactNode
  testId?: string
}) {
  return (
    <div
      className={`alert ${props.tone}`}
      role={props.tone === 'info' ? 'status' : 'alert'}
      title={props.title}
      data-testid={props.testId}
    >
      <div className="head">
        {props.head} <span>{props.text}</span>
      </div>
      <span className="when">{props.at}</span>
      {props.children}
    </div>
  )
}
