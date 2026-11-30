import type { AppState, ControlsData } from '../api'
import { Row, Switch } from '../shell/controls'

export function GlobalShortcuts({ data, state, save, error }: {
  data: ControlsData
  state: AppState
  save: (changes: Record<string, string>) => Promise<boolean>
  error?: string
}) {
  const problem = error || state.controls?.globalKeyboard?.error
  return (
    <>
      <Row>
        <Switch label="Global keyboard shortcuts" testId="global-shortcuts" checked={data.settings['global.enabled'] === 'true'}
          onChange={(enabled) => void save({ 'global.enabled': String(enabled) })} />
      </Row>
      <Row className="hint-row">
        <span className="hint">Use these shortcuts while another app has focus, except Enter, Esc, the media keys, and Settings; that app also receives the keys</span>
      </Row>
      {problem && <Row><span className="errtext" role="alert">{problem}</span></Row>}
    </>
  )
}

/** The gamepad and wheel's own switch: they are read by the app itself, so it needs no system's global keyboard. */
export function GlobalJoysticks({ data, state, save, error }: {
  data: ControlsData
  state: AppState
  save: (changes: Record<string, string>) => Promise<boolean>
  error?: string
}) {
  // The app's state first: its own input switches it from a game, after the page loaded the bindings.
  const on = state.controls?.globalJoysticks ?? data.settings['global.joysticks'] === 'true'
  return (
    <>
      <Row>
        <Switch label="Global controllers" testId="global-joysticks" checked={on}
          onChange={(enabled) => void save({ 'global.joysticks': String(enabled) })} />
      </Row>
      <Row className="hint-row">
        <span className="hint">Use the gamepad and wheel inputs while another app has focus, except Settings; that app also receives them</span>
      </Row>
      {error && <Row><span className="errtext" role="alert">{error}</span></Row>}
    </>
  )
}
