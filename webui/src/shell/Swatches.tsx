// Colours to choose one from, as the accent's: round dots in Classic, square tiles in Fluent (styles/swatches.css,
// styles/fluent/). No other control picks a colour.
import type { CSSProperties } from 'react'
import type { Choice } from './controls'

/**
 * Colour swatches side by side, the chosen one ringed: each a radio named by its tooltip, its colour the choice's value
 * (#rrggbb). Each one's data-testid is [testId] and the colour without its #.
 */
export function Swatches(props: {
  label: string
  value: string
  options: readonly Choice[]
  onChange: (value: string) => void
  testId: string
}) {
  const value = props.value.toLowerCase()
  return (
    <span className="swatches" role="radiogroup" aria-label={props.label}>
      {props.options.map(([color, name]) => (
        <button
          key={color}
          type="button"
          role="radio"
          aria-checked={color === value}
          aria-label={name}
          title={name}
          className={color === value ? 'swatch on' : 'swatch'}
          style={{ '--swatch': color } as CSSProperties}
          data-testid={`${props.testId}-${color.slice(1)}`}
          onClick={() => props.onChange(color)}
        />
      ))}
    </span>
  )
}
