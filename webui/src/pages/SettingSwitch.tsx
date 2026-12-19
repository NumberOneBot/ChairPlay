import type { ControlsData } from '../api'
import { Row, Switch } from '../shell/controls'

/**
 * An input.properties switch saved at once, with its hint and its problem. Another app's profile holds it at the value
 * that profile needs (owner, 2026-12-11), so it is locked while that app holds one; the app's data shows that value.
 */
export function SettingSwitch({ data, save, setting, checked, testId, label, hint, problem }: {
  data: ControlsData
  save: (changes: Record<string, string>) => Promise<boolean>
  setting: string
  checked: boolean
  testId: string
  label: string
  hint: string
  problem?: string | null
}) {
  return (
    <>
      <Row title={data.held ? 'Change this while no other app uses a profile' : undefined}>
        <Switch label={label} testId={testId} checked={checked} disabled={data.held}
          onChange={(enabled) => void save({ [setting]: String(enabled) })} />
      </Row>
      <Row className="hint-row">
        <span className="hint">{hint}</span>
      </Row>
      {problem && <Row><span className="errtext" role="alert">{problem}</span></Row>}
    </>
  )
}
