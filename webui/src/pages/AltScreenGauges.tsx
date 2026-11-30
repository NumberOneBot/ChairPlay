import type { AppState } from '../api'
import { keyLabel } from '../ControlsScreen'
import { Group, Row, Segmented, Switch, type Choice } from '../shell/controls'
import type { Settings } from '../shell/useSettings'

/** gps.gauges: how large the gauges show. */
const SIZES: readonly Choice[] = [
  ['large', 'Large'],
  ['small', 'Small'],
]

/** gps.gauges.style: how the dials are graduated and their needles colored. */
const STYLES: readonly Choice[] = [
  ['german', 'German', 'Both dials clockwise over the top, the needles in the accent color'],
  ['italian', 'Italian', 'Both dials from 6 o’clock to 3, with yellow needles'],
  [
    'british',
    'British',
    'The dials turn apart, the speedometer from 5 o’clock to 1 and the tachometer back from 7 to 11, with green needles',
  ],
]

/** gps.wheel: what the gauges' steering wheel shows. */
const WHEEL: readonly Choice[] = [
  ['steering', 'Steering'],
  ['heading', 'Heading'],
]

/** The hint under Wheel, for the choice made only, as GPS method's is. */
const WHEEL_HINTS: Readonly<Record<string, string>> = {
  steering: 'Track-up maps (Google Maps): the wheel follows input, car fixed up.',
  heading: 'North-up maps (Apple Maps): the wheel shows the car’s course.',
}

/** The speedometer and tachometer on the AltScreen: whether they show, and how. They need neither drive mode nor the GPS. */
export function AltScreenGauges({ state, settings }: { state: AppState; settings: Settings }) {
  const { value, save } = settings
  const keys = state.controls?.keys
  const wheel = value('gps.wheel') || 'steering'
  const keyHint = (key?: string | null) => (key ? ` (${keyLabel(key)})` : '')
  return (
    <>
      <Group title="Gauges" />
      <Row title={`Show the speedometer and tachometer on the AltScreen${keyHint(keys?.['gauges.show'])}`}>
        <Switch
          label="Show gauges"
          checked={value('gps.gauges.show') === 'true'}
          onChange={(on) => save({ 'gps.gauges.show': String(on) })}
          testId="gauges-show"
        />
      </Row>
      <Row label="Speed units" title="Choose kilometers or miles per hour for the gauges and speed readings">
        <Segmented
          label="Speed units"
          testId="gauges-units"
          value={value('gps.units') || 'metric'}
          options={[
            ['metric', 'km/h'],
            ['imperial', 'mph'],
          ]}
          onChange={(units) => save({ 'gps.units': units })}
        />
      </Row>
      <Row
        label="Wheel"
        title="Which way the gauges' steering wheel points: the car's heading (north up) or its steering input (track up)"
      >
        <Segmented
          label="Wheel"
          testId="gauges-wheel"
          value={wheel}
          options={WHEEL}
          onChange={(choice) => save({ 'gps.wheel': choice })}
        />
      </Row>
      <Row className="hint-row">
        <span className="hint">{WHEEL_HINTS[wheel] ?? WHEEL_HINTS.steering}</span>
      </Row>
      <Row
        label="Size"
        title={`The gauges as tall as the AltScreen, or small in its lower corners${keyHint(keys?.gauges)}`}
      >
        {/* Its group's name is not "Size": the frame's size row has that one. */}
        <Segmented
          label="Gauge size"
          testId="gps-gauges"
          value={value('gps.gauges') || 'large'}
          options={SIZES}
          onChange={(size) => save({ 'gps.gauges': size })}
        />
      </Row>
      <Row label="Style" title="How the dials are graduated and their needles colored">
        <Segmented
          label="Gauge style"
          testId="gauges-style"
          value={value('gps.gauges.style') || 'german'}
          options={STYLES}
          onChange={(style) => save({ 'gps.gauges.style': style })}
        />
      </Row>
    </>
  )
}
