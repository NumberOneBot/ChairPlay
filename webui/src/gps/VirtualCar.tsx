import type { AppState, Backend } from '../api'
import { keyLabel } from '../ControlsScreen'
import { Group, Row, Segmented, Switch, type Choice } from '../shell/controls'
import type { Settings } from '../shell/useSettings'
import { parts } from '../pages/parts'

/** gps.car.handling: how the car turns. */
const HANDLING: readonly Choice[] = [
  ['gentle', 'Gentle'],
  ['normal', 'Normal'],
  ['sharp', 'Sharp'],
]

/** How the car goes and what drives it, for the Virtual car group's note. */
function going(state: AppState, imperial: boolean): string | undefined {
  const car = state.gps
  if (!car) return undefined
  const speed = imperial ? `${Math.round(car.speed / 1.609344)} mph` : `${car.speed} km/h`
  return [speed, `${car.rpm} rpm`, car.gear, car.gamepad ? 'Gamepad connected' : 'No gamepad'].join(' · ')
}

/**
 * The Virtual car group: the simulated car's drive mode, power, mass, and handling.
 *
 * [held] says why the whole group waits, or null. [modelHeld] says why power, mass and handling wait, as while a track drives.
 * Drive mode stays usable even then, since the track blocks only its keys.
 */
export function VirtualCar({
  state,
  backend,
  settings,
  held,
  modelHeld,
}: {
  state: AppState
  backend: Backend
  settings: Settings
  held: string | null
  modelHeld: string | null
}) {
  const { value, save } = settings
  const { field } = parts(settings)
  const driveKey = state.controls?.keys.drive
  return (
    <>
      <Group title="Virtual car" note={going(state, value('gps.units') === 'imperial')} noteTestId="gps-car-going" />
      <div className={held ? 'held' : undefined} inert={held !== null} title={held ?? undefined}>
        <Row
          title={`Drive the GPS car with the Drive mode bindings on the Input page${driveKey ? ` (${keyLabel(driveKey)})` : ''}`}
        >
          <Switch
            label="Drive mode"
            checked={state.gps?.keyboard ?? false}
            onChange={(on) => void backend.driveMode(on)}
            testId="drive-mode"
          />
        </Row>
        <div
          className={modelHeld ? 'held' : undefined}
          inert={modelHeld !== null}
          title={modelHeld ?? undefined}
          data-testid="car-model-hold"
        >
          <Row label="Power and mass" title="The car's power and mass, which set how it pulls and how fast it goes">
            {field('gps.car.power.hp', 'Power', '300')}
            <span className="unit">hp</span>
            {field('gps.car.mass.kg', 'Mass', '1500')}
            <span className="unit">kg</span>
          </Row>
          <Row label="Handling" title="How fast the car turns standing and slow, and how well it holds a fast corner">
            <Segmented
              label="Handling"
              value={value('gps.car.handling') || 'normal'}
              options={HANDLING}
              onChange={(handling) => save({ 'gps.car.handling': handling })}
            />
          </Row>
        </div>
      </div>
    </>
  )
}
