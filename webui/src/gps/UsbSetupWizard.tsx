import type { Backend } from '../api'
import type { SetupStep, UsbSetupView } from '../gpsApi'
import { Step } from '../setup/GetStarted'
import type { StepState } from '../setup/steps'
import { BackIcon } from './icons'
import { SetupStepBody } from './SetupStepBody'

const STEPS: readonly (readonly [SetupStep, title: string])[] = [
  ['usb', 'Connect iPhone'],
  ['trust', 'Trust this computer'],
  ['developer-mode', 'Turn on Developer Mode'],
  ['tools', 'Install developer tools'],
  ['ready', 'Finish setup'],
]

/**
 * The USB GPS setup wizard, shown in place of the GPS page.
 *
 * The header button goes back. The app's current step is open, earlier ones done, later ones waiting.
 * Cancel and, once ready, the final action stay at the bottom.
 * Everything shown comes from the app's state; the buttons only send requests.
 */
export function UsbSetupWizard({
  setup,
  backend,
  enabled,
}: {
  setup: UsbSetupView
  backend: Backend
  /** The saved simulation switch; when on, the final action starts USB GPS whatever the setup's intent. */
  enabled: boolean
}) {
  const at = STEPS.findIndex(([name]) => name === setup.current)
  const ask = (action: 'cancel' | 'enable' | 'done') => {
    if (setup.operationId !== null) void backend.usbSetupAction(setup.operationId, action)
  }
  const ready = setup.current === 'ready'
  // Done only ends a setup made for preparing with the simulation off; otherwise the final action starts USB GPS.
  const starts = enabled || setup.intent !== 'prepare'
  return (
    <div className="usb-setup">
      <h3 className="grp back">
        <button type="button" title="Cancel the setup and go back" onClick={() => ask('cancel')}>
          <BackIcon />
          USB GPS setup
        </button>
      </h3>
      {/* Only the steps scroll; the header and the foot stay in place */}
      <div className="setup-steps">
        {STEPS.map(([name, title], index) => {
          const state: StepState =
            name === 'ready' && ready ? 'done' : index === at ? 'now' : setup.steps[name].status === 'done' ? 'done' : 'todo'
          const note = state === 'done' ? (name === 'usb' ? (setup.device?.name ?? 'Ready') : 'Ready') : ''
          return (
            <Step key={name} n={index + 1} state={state} title={title} note={note} open={name === 'ready' && ready}>
              <SetupStepBody step={name} setup={setup} backend={backend} />
            </Step>
          )
        })}
      </div>
      <div className="setup-foot">
        <button type="button" className="btn" title="Close the setup" onClick={() => ask('cancel')}>
          Cancel
        </button>
        {ready && (
          <button
            type="button"
            className="btn primary"
            title={starts ? 'Start sending the position over USB' : 'Finish the setup without starting the simulation'}
            onClick={() => ask(starts ? 'enable' : 'done')}
          >
            {starts ? 'Enable USB GPS' : 'Done'}
          </button>
        )}
      </div>
    </div>
  )
}
