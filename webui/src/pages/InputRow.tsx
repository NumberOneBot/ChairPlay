import type { ActionKeys } from '../api'
import { keyLabel } from '../ControlsScreen'
import { Row } from '../shell/controls'
import { ReconnectIcon } from '../shell/icons'
import { MouseIcon, PadIcon, WheelIcon } from '../shell/inputIcons'
import { LockIcon } from '../shell/lucideIcons'
import { inputLook } from './inputNames'
import { ANALOG_ACTIONS, FIXED_REASON, type Wait } from './useInputWait'

/** Up to five inputs an action, keys, buttons and axes together: the + goes at five. */
export const MOST_KEYS = 5

/**
 * One action: its inputs as chips (a click waits for another in place of it, a right-click removes it), the wait chip,
 * + for one more, and Reset when they differ from the defaults.
 */
export function InputRow(props: {
  id: string
  label: string
  title?: string
  action: ActionKeys
  devices: Record<string, string>
  wait: Wait | null
  notice: string | null
  error?: string
  onWait: (index: number | null) => void
  onSave: (names: string[]) => void
}) {
  const { id, action, wait } = props
  const waitingHere = wait?.action === id
  // The row keeps a mark where the input goes; what to do shows in the middle of the window, over the page dimmed.
  const waitChip = (
    <span key="wait" className="kbd wait" data-testid="input-wait">
      …
    </span>
  )
  const waitPanel = waitingHere && (
    <div className="input-wait-veil">
      <div className="input-wait-panel" role="dialog" aria-label={props.label}>
        <div className="input-wait-action">{props.label}</div>
        <div>{ANALOG_ACTIONS.has(id) ? 'Move a stick or a wheel' : 'Press a key or button, or move an axis'}</div>
        <div className="input-wait-hint">Esc cancels</div>
        {props.notice && <div className="errtext">{props.notice}</div>}
      </div>
    </div>
  )
  const remove = (index: number) => props.onSave(action.keys.filter((_, other) => other !== index))
  const differs =action.keys.join() !== action.defaults.join()
  return (
    <Row label={props.label} title={props.title} className="keys-row">
      {action.keys.map((name, index) => {
        if (action.fixed.some((fixed) => fixed.toLowerCase() === name.toLowerCase())) {
          return (
            <span key={name} className="kbd lock" title={FIXED_REASON[name.toLowerCase()]}>
              {keyLabel(name)}
              <LockIcon />
            </span>
          )
        }
        if (waitingHere && wait.index === index) return waitChip
        const look = inputLook(name, props.devices)
        return (
          <button
            key={name}
            type="button"
            className="kbd"
            data-testid={`chip-${id}-${index}`}
            title={look.title}
            onClick={() => props.onWait(index)}
            onContextMenu={(event) => {
              event.preventDefault()
              remove(index)
            }}
            onKeyDown={(event) => {
              if (event.key === 'Delete') remove(index)
            }}
          >
            {look.device === 'pad' && <PadIcon />}
            {look.device === 'wheel' && <WheelIcon />}
            {look.device === 'mouse' && <MouseIcon />}
            {look.text}
            {/* Remove's cross, drawn by the stylesheet (keys.css) */}
            <span
              aria-hidden
              className="kbd-x"
              data-testid={`remove-${id}-${index}`}
              onClick={(event) => {
                event.stopPropagation()
                remove(index)
              }}
            />
          </button>
        )
      })}
      {waitingHere && wait.index === null && waitChip}
      {action.keys.length === 0 && !waitingHere && <span className="off">Off</span>}
      {action.keys.length < MOST_KEYS && !waitingHere && (
        <button
          type="button"
          className="add"
          data-testid={`add-${id}`}
          aria-label="Add a key, button, or axis"
          title="Add a key, button, or axis"
          onClick={() => props.onWait(null)}
        />
      )}
      {differs && !waitingHere && (
        <button
          type="button"
          className="reset"
          aria-label="Reset"
          data-testid={`reset-${id}`}
          title={`Use the defaults: ${action.defaults.map((name) => inputLook(name, props.devices).text).join(', ') || 'none'}`}
          onClick={() => props.onSave(action.defaults)}
        >
          <ReconnectIcon />
        </button>
      )}
      {waitPanel}
      {props.error && <span className="errtext">{props.error}</span>}
    </Row>
  )
}
