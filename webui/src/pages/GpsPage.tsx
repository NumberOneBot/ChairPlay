import { useId } from 'react'
import type { AppState, Backend } from '../api'
import { GpsNotices } from '../gps/GpsNotices'
import { iphoneStatus } from '../gps/iphoneStatus'
import { EnableRow, MethodRows } from '../gps/MethodRows'
import { outputOf, usbGpsReady } from '../gps/output'
import { TrackPlayback } from '../gps/TrackPlayback'
import { trackOwnsCar } from '../gps/trackRules'
import { UsbSetupWizard } from '../gps/UsbSetupWizard'
import { WhenSupported } from '../i18n/platform'
import { VirtualCar } from '../gps/VirtualCar'
import { Group, Row } from '../shell/controls'
import type { Settings } from '../shell/useSettings'
import { CityPresets } from './CityPresets'
import { Compass, HeadingField, PositionFields, placeOf } from './gpsFields'
import { pendingOf } from './parts'
import { WindowsLocationButton } from './WindowsLocationButton'

/**
 * The spoofed GPS: whether and how the iPhone navigates by the car ChairPlay drives.
 *
 * The position goes over CarPlay or a USB cable; while the USB setup is open, it replaces the page.
 * Position and heading follow the car as it drives. The car's own settings and gauges come last.
 */
export function GpsPage({ state, backend, settings }: { state: AppState; backend: Backend; settings: Settings }) {
  const pending = pendingOf(state)
  const { value } = settings
  const output = outputOf(state, settings)
  const usb = output.selected === 'usb'
  const setup = state.gps?.usbSetup
  // Where the car is and which way it faces now, while the app runs; else as saved.
  const heading = state.gps ? String(state.gps.heading) : value('gps.heading') || '0'
  const ids = useId()

  if (setup?.open) {
    return (
      <UsbSetupWizard setup={setup} backend={backend} enabled={output.enabledIntent} />
    )
  }

  // With the GPS off, the rest of the page is held. So is it while a USB GPS isn't sending,
  // except Position when a missing position is the reason.
  const off = !output.enabledIntent
  // Until the reconnect the old method stays in force, so only a USB GPS already in force counts as not sending.
  const notSending = usb && output.applied === 'usb' && output.availability !== 'ready'
  // With no place for the car at all, Position stays open whatever the switch says: it is how the car gets one.
  const placed = placeOf(state.gps, value('gps.start')) !== null
  const positionHeld = placed && (off || (notSending && output.reason !== 'no-position'))
  const carHeld = off || notSending
  // The city presets and Track playback show for a ready USB GPS only, held with the rest while the switch is off.
  const usbReady = usbGpsReady(output)
  const holdTitle = (held: boolean) =>
    !held
      ? null
      : off
        ? 'Turn on signal simulation to set it'
        : output.reason === 'no-position'
          ? 'Set a position first'
          : 'Connect the iPhone first'
  // A playing or paused recording drives the car, so Position and the car's driving settings wait for Stop.
  // That holds only while Track playback and its Stop are on the page.
  // Drive mode stays free, though its keys are blocked and its gauges show the recording.
  const trackDrives =
    usbReady && trackOwnsCar(state.gps?.track) ? 'Stop track playback to move the car yourself' : null
  const positionHold = holdTitle(positionHeld) ?? trackDrives
  // Sending speed and heading over CarPlay (gps.wheel.speed, gps.heading.send) is on by default, a hand edit only.
  return (
    <>
      <GpsNotices output={output} backend={backend} />
      <Group title="GPS" />
      <>
        <EnableRow output={output} backend={backend} pending={pending} />
        <MethodRows output={output} backend={backend} pending={pending} />
        <Row label="iPhone">{iphoneStatus(output, state.gps)}</Row>
        {/* Where the car is, apart from the car itself, whose own settings grow. */}
        <Group title="Position" />
        <div
          className={positionHold ? 'held' : undefined}
          inert={positionHold !== null}
          title={positionHold ?? undefined}
          data-testid="gps-position-hold"
        >
          <WhenSupported feature="location">
            <Row>
              <WindowsLocationButton backend={backend} settings={settings} heading={heading} />
            </Row>
          </WhenSupported>
          <Row
            label="Coordinates"
            title="Where the car is now, following it as it drives; change it to move the car there, or paste a map link"
          >
            <PositionFields settings={settings} car={state.gps} heading={heading} />
          </Row>
          {/* USB GPS sends the position only; the iPhone works out the heading itself. */}
          {usb && (
            <Row className="hint-row">
              <span className="hint">
                USB GPS sends no heading, which can affect how the car turns on the map
              </span>
            </Row>
          )}
          {usbReady && <CityPresets settings={settings} place={placeOf(state.gps, value('gps.start'))} />}
          {/* By default the iPhone takes its time zone from where it is, so a car moved far shifts its clock. */}
          {usbReady && (
            <Row className="hint-row">
              <span className="hint">
                The iPhone takes its time zone from its location, so its clock changes as the car crosses time zones. To
                keep it, turn off the automatic time zone in Settings › General › Date &amp; Time on the iPhone.
              </span>
            </Row>
          )}
          {!usb && value('gps.heading.send') !== 'false' && (
            <Row
              label="Heading"
              htmlFor={`${ids}-heading`}
              title="Which way the car faces now: 0° is north, 90° east; change it to turn the car"
            >
              <HeadingField settings={settings} shown={heading} id={`${ids}-heading`} />
              <Compass heading={Number(heading) || 0} />
            </Row>
          )}
        </div>
        {usbReady && <TrackPlayback output={output} track={state.gps?.track ?? null} backend={backend} />}
        <VirtualCar
          state={state}
          backend={backend}
          settings={settings}
          held={carHeld ? holdTitle(true) : null}
          modelHeld={carHeld ? null : trackDrives}
        />
      </>
    </>
  )
}
