import { useEffect, useState } from 'react'
import type { AppState, Backend, DemoKind, FolderSizes } from '../api'
import { keyLabel } from '../ControlsScreen'
import { PhoneIcon, PlayIcon, StopIcon } from '../gps/icons'
import { WhenSupported } from '../i18n/platform'
import { Group, Row, Segmented, Slider, Switch, type Choice } from '../shell/controls'
import { LogsIcon, ScreenshotsIcon } from '../shell/icons'
import type { Settings } from '../shell/useSettings'
import { byteSize } from './byteSize'
import { Changed, parts, pendingOf } from './parts'

/** The logs and screenshots folders' sizes, read as the page opens: adding them up walks every file in them. */
function useFolderSizes(backend: Backend): FolderSizes {
  const [sizes, setSizes] = useState<FolderSizes>({})
  useEffect(() => {
    let open = true
    backend.folderSizes().then(
      (next) => open && setSizes(next),
      () => {},
    )
    return () => {
      open = false
    }
  }, [backend])
  return sizes
}

const LEVELS: readonly Choice[] = [
  ['error', 'Errors'],
  ['warning', 'Warnings'],
  ['info', 'Info'],
  ['debug', 'Debug'],
  ['trace', 'Trace'],
]

const DEMOS: readonly (readonly [kind: DemoKind, label: string, title: string])[] = [
  ['maneuvers', 'HUD maneuvers', "Play a made-up route on the AltScreen's HUD"],
  ['lanes', 'HUD lane changes', "Switch the lanes under one maneuver on the AltScreen's HUD"],
  ['gauges', 'Gauges', "Run the gauges up and down on the AltScreen, large, in the style set on the AltScreen page"],
]

/**
 * Experiments and diagnostics: the log level, the CarPlay data log, the log folders, and the demos.
 *
 * The AltScreen's demos play without an iPhone, and the volume follows the speed slider without a game.
 */
export function ExperimentsPage({
  state,
  backend,
  settings,
}: {
  state: AppState
  backend: Backend
  settings: Settings
}) {
  const demo = state.demo
  const { note } = parts(settings)
  const screenshotKey = state.controls?.keys.screenshot
  const sizes = useFolderSizes(backend)
  // No AltScreen in this connection, or one turned off on its page since: no demo starts; one playing can stop.
  const off = !demo?.available || settings.value('altscreen.enabled') !== 'true'
  const speedLevel = Number(settings.value('audio.speed.volume') || '0')
  const imperial = settings.value('gps.units') === 'imperial'
  return (
    <>
      <Group title="Logs" note={note(['log.carplay.data'])} />
      <Row label="Log level" title="How much the app's log in the logs folder tells; Trace adds every packet">
        <Segmented
          label="Log level"
          testId="log-level"
          value={settings.value('log.level') || 'info'}
          options={LEVELS}
          onChange={(level) => settings.save({ 'log.level': level })}
        />
      </Row>
      <Row
        label="CarPlay data"
        title="The iPhone's route, song, call, and battery messages, one JSON object a line, in the logs folder"
      >
        <Switch
          label="Write the iPhone's messages to a file"
          testId="carplay-data-log"
          checked={settings.value('log.carplay.data') === 'true'}
          onChange={(checked) => settings.save({ 'log.carplay.data': String(checked) })}
        />
        <Changed keys={['log.carplay.data']} pending={pendingOf(state)} />
      </Row>
      <Row label="Folders">
        <span className="folder">
          <button
            type="button"
            className="btn small"
            data-testid="folder-logs"
            title="Open the logs folder in File Explorer"
            onClick={() => backend.open('logs')}
          >
            <LogsIcon />
            Logs
          </button>
          {sizes.logs ? <span className="folder-size" data-testid="folder-logs-size">{byteSize(sizes.logs)}</span> : null}
        </span>
        <span className="folder">
          <button
            type="button"
            className="btn small"
            data-testid="folder-screenshots"
            title={`Open the screenshots folder in File Explorer${screenshotKey ? ` (${keyLabel(screenshotKey)} saves to it)` : ''}`}
            onClick={() => backend.open('screenshots')}
          >
            <ScreenshotsIcon />
            Screenshots
          </button>
          {sizes.screenshots ? <span className="folder-size" data-testid="folder-screenshots-size">{byteSize(sizes.screenshots)}</span> : null}
        </span>
        {/* Only once a package of developer tools is downloaded: the app reports a size then. */}
        {sizes.developerTools !== undefined && (
          <span className="folder">
            <button
              type="button"
              className="btn small"
              data-testid="folder-developer-tools"
              title="Open the developer tools folder in File Explorer"
              onClick={() => backend.open('developer-tools')}
            >
              <PhoneIcon />
              Developer tools
            </button>
            {sizes.developerTools ? (
              <span className="folder-size" data-testid="folder-developer-tools-size">{byteSize(sizes.developerTools)}</span>
            ) : null}
          </span>
        )}
      </Row>
      <WhenSupported feature="gameBridge">
        <Group title="Integrations" note="With other apps on this PC" />
        {/* Its controls work without the GPS; its position drives the GPS car only while the GPS is on. */}
        <Row
          label="Telemetry"
          title="Take the CarPlay knob and buttons, and the GPS car's position, from the telemetry another app sends"
        >
          <Switch
            label="Receive from other apps"
            testId="integrations-telemetry"
            checked={settings.value('bridge.telemetry') === 'true'}
            onChange={(checked) => settings.save({ 'bridge.telemetry': String(checked) })}
          />
        </Row>
        <Row
          label="CarPlay picture"
          title="Let another app on this PC show the CarPlay picture on its own screen"
        >
          <Switch
            label="Publish as a shared texture"
            testId="integrations-picture"
            checked={settings.value('bridge.picture') === 'true'}
            onChange={(checked) => settings.save({ 'bridge.picture': String(checked) })}
          />
        </Row>
        {/* Held while the picture isn't shared: there is nothing to show the indicators on. */}
        <Row
          label="Overlay indicators"
          title={
            settings.value('bridge.picture') === 'true'
              ? 'Show the volume and the brightness over the shared picture for 2 seconds as they change'
              : 'Turn on Publish as a shared texture first'
          }
        >
          {/* Pill sits under the top edge; Notch looks like a MacBook's notch on it. */}
          <Segmented
            label="Overlay indicators"
            testId="integrations-osd"
            value={settings.value('bridge.osd') || 'pill'}
            options={[
              ['off', 'Off'],
              ['pill', 'Pill'],
              ['notch', 'Notch'],
            ]}
            disabled={settings.value('bridge.picture') !== 'true'}
            onChange={(chosen) => settings.save({ 'bridge.osd': chosen })}
          />
        </Row>
      </WhenSupported>
      <Group title="Demos" />
      {/* Keys like Track playback's, one per demo; the playing one stops it. */}
      <Row label="AltScreen" className="track-keys-row">
        <span className="track-keys demos" role="group" aria-label="AltScreen demos">
          {DEMOS.map(([kind, label, title]) => {
            const playing = demo?.playing === kind
            return (
              <button
                key={kind}
                type="button"
                className={playing ? 'key lead' : 'key'}
                data-testid={`hud-demo-${kind}`}
                aria-pressed={playing}
                disabled={off && !playing}
                title={playing ? 'Stop the demo' : off ? 'Turn on the AltScreen on its page first' : title}
                onClick={() => backend.demo(playing ? null : kind)}
              >
                {playing ? <StopIcon /> : <PlayIcon />}
                {label}
              </button>
            )
          })}
        </span>
      </Row>
      <Row label="Volume with speed" title="How much CarPlay's volume rises with a car's speed">
        <Slider
          label="Volume with speed"
          testId="speed-volume-level"
          max={7}
          marks={7}
          value={speedLevel}
          format={(level) => (level === 0 ? 'Off' : String(level))}
          onRelease={(level) => settings.save({ 'audio.speed.volume': String(level) })}
        />
      </Row>
      <Row className="hint-row">
        {/* The numbers are SpeedVolume.kt's */}
        <span className="hint">
          Carmakers use GALA to cover engine and wind noise.
          <br />
          1 is the gentlest, 7 the strongest.
          <br />
          Each level adds 2 dB at {imperial ? '112 mph' : '180 km/h'}, 2 s up, 4 s down.
        </span>
      </Row>
      <Row
        label="Car speed"
        title={
          demo?.speed == null
            ? "Close the app that sends its car's speed first"
            : speedLevel === 0
              ? 'Set Volume with speed first'
              : "Hear CarPlay's volume as a car at this speed raises it"
        }
      >
        <Slider
          label="Car speed"
          testId="demo-speed"
          disabled={demo?.speed == null || speedLevel === 0}
          max={200}
          step={5}
          marks={20}
          value={demo?.speed ?? 0}
          format={(kmh) => String(imperial ? Math.round(kmh / 1.609344) : kmh)}
          onChange={(kmh) => backend.demoSpeed(kmh)}
        />
        <span className="unit">{imperial ? 'mph' : 'km/h'}</span>
      </Row>
    </>
  )
}
