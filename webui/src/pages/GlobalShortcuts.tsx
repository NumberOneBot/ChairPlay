import type { AppState, ControlsData } from '../api'
import { Row, Switch } from '../shell/controls'

/** Both switches act as on while another app holds an input profile (owner, 2026-12-11). */
const HELD = 'On while another app uses a profile'

export function GlobalShortcuts({ data, state, save, error }: {
  data: ControlsData
  state: AppState
  save: (changes: Record<string, string>) => Promise<boolean>
  error?: string
}) {
  const problem = error || state.controls?.globalKeyboard?.error
  return (
    <>
      <Row title={data.held ? HELD : undefined}>
        <Switch label="Global keyboard shortcuts" testId="global-shortcuts" checked={data.settings['global.enabled'] === 'true'}
          disabled={data.held} onChange={(enabled) => void save({ 'global.enabled': String(enabled) })} />
      </Row>
      <Row className="hint-row">
        <span className="hint">Use these shortcuts while another app has focus, except the media keys; that app also receives the keys</span>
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
  // The app's state first: another app's profile turns it on after the page loaded the bindings.
  const on = state.controls?.globalJoysticks ?? data.settings['global.joysticks'] === 'true'
  return (
    <>
      <Row title={data.held ? HELD : undefined}>
        <Switch label="Global controllers" testId="global-joysticks" checked={on}
          disabled={data.held} onChange={(enabled) => void save({ 'global.joysticks': String(enabled) })} />
      </Row>
      <Row className="hint-row">
        <span className="hint">Use the gamepad and wheel inputs while another app has focus; that app also receives them</span>
      </Row>
      {error && <Row><span className="errtext" role="alert">{error}</span></Row>}
    </>
  )
}
