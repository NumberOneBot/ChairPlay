import type { Backend } from '../api'
import type { GpsOutput } from '../gpsApi'
import { supports } from '../i18n/platform'
import { Changed, type Pending } from '../pages/parts'
import { Row, Segmented, Switch, type Choice } from '../shell/controls'
import { UsbIcon } from './icons'

const METHODS: readonly Choice[] = [
  ['carplay', 'CarPlay'],
  ['usb', 'USB'],
]

// The held switch's tooltip: what brings the phone back, by why it is out of reach.
const WAIT_TITLE: Partial<Record<NonNullable<GpsOutput['reason']>, string>> = {
  'usb-not-connected': 'Connect your iPhone with a USB cable to resume simulation',
  'usb-driver-off': 'Open Apple Devices and connect your iPhone with a USB cable to resume simulation',
}

/** True when USB GPS is on but the phone is out of reach; the switch then stays checked and disabled. */
export function waitsForCable(output: GpsOutput): boolean {
  return (
    output.enabledIntent &&
    output.selected === 'usb' &&
    output.availability !== 'ready' &&
    output.reason !== null &&
    output.reason in WAIT_TITLE
  )
}

/** The Enable signal simulation switch, shared by both methods. */
export function EnableRow({ output, backend, pending }: { output: GpsOutput; backend: Backend; pending: Pending }) {
  // Only the switch waits for the phone or a running operation; the rest of the window stays usable.
  const waiting = waitsForCable(output)
  const busy = output.operation !== null
  return (
    <Row title={waiting ? WAIT_TITLE[output.reason!] : undefined}>
      <Switch
        label="Enable signal simulation"
        testId="gps-enable"
        checked={output.enabledIntent}
        disabled={waiting || busy}
        onChange={(enabled) => void backend.gpsEnabled(enabled)}
      />
      <Changed keys={['gps.enabled']} pending={pending} />
    </Row>
  )
}

/** The GPS method choice, CarPlay or USB, with each method's hint and USB's setup button. */
export function MethodRows({ output, backend, pending }: { output: GpsOutput; backend: Backend; pending: Pending }) {
  return (
    <>
      {/* Without USB GPS on this system, CarPlay is the only method, so there is no choice. */}
      {supports('usbGps') && <Row label="GPS method" title="Send the position over the CarPlay connection, or over a USB cable">
        <Segmented
          label="GPS method"
          value={output.selected}
          options={METHODS}
          testId="gps-method"
          onChange={(method) => void backend.gpsMethod(method as GpsOutput['selected'], output.generation)}
        />
        {/* The same Advanced tag as other advanced controls (AltScreen, Audio) */}
        {output.selected === 'usb' && <span className="exp">Advanced</span>}
        {/* A new method applies at the next connection, marked like any such setting */}
        <Changed keys={['gps.method']} pending={pending} />
      </Row>}
      {output.selected === 'carplay' && (
        <Row className="hint-row">
          <span className="hint">
            In a real car, CarPlay GPS refines the iPhone’s position with the car’s stronger antenna, so the iPhone
            accepts it only within about 80 km (50 mi) of its real location.
          </span>
        </Row>
      )}
      {output.selected === 'usb' && (
        <>
          <Row className="hint-row">
            <span className="hint">
              Requires enabling Developer Mode and downloading additional developer tools. CarPlay stays connected
              over Wi-Fi; GPS coordinates are sent over USB.
            </span>
          </Row>
          <Row>
            <button
              type="button"
              className="btn small"
              title="Set up the iPhone for USB GPS"
              onClick={() => void backend.openUsbSetup(output.enabledIntent ? 'resume' : 'prepare')}
            >
              <UsbIcon />
              USB setup
            </button>
          </Row>
        </>
      )}
    </>
  )
}
