import type { CSSProperties } from 'react'
import type { Choice } from './controls'

/**
 * Color swatches for a color setting such as the accent, the chosen one ringed.
 *
 * Each choice's value is a #rrggbb color and its text names it for screen readers and the tooltip.
 * Classic draws round dots, Fluent square tiles.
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
