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

/**
 * held.screen.lock: another app's profile keeps to the keys that bring CarPlay back while the car's screen lacks it
 * (owner, 2026-12-16); it keeps its value while that app holds a profile, locked as the global switches are.
 */
export function HeldScreenLock({ data, save, error }: {
  data: ControlsData
  save: (changes: Record<string, string>) => Promise<boolean>
  error?: string
}) {
  return (
    <>
      <Row title={data.held ? 'Change this while no other app uses a profile' : undefined}>
        <Switch label="Limit another app's profile" testId="held-screen-lock"
          checked={data.settings['held.screen.lock'] !== 'false'} disabled={data.held}
          onChange={(enabled) => void save({ 'held.screen.lock': String(enabled) })} />
      </Row>
      <Row className="hint-row">
        <span className="hint">While the car's screen shows its own picture, only the car screen and Siri keys act; with the car switched off or the app's window not in front, none</span>
      </Row>
      {error && <Row><span className="errtext" role="alert">{error}</span></Row>}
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
