import { useEffect, useState } from 'react'
import type { AppState, Backend, DemoKind, FolderSizes } from '../api'
import { keyLabel } from '../ControlsScreen'
import { icons } from '../controlsIcons'
import { PhoneIcon, StopIcon } from '../gps/icons'
import { WhenSupported } from '../i18n/platform'
import { Group, Row, Segmented, Switch, type Choice } from '../shell/controls'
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
  ['maneuvers', 'Maneuvers', "Play a made-up route on the AltScreen's HUD"],
  ['lanes', 'Lane changes', "Switch the lanes under one maneuver on the AltScreen's HUD"],
  ['gauges', 'Gauges', "Run the gauges up and down on the AltScreen, large, in the style set on the AltScreen page"],
]

/**
 * What is still being tried, and what helps to look into it: the HUD's demos, played on the AltScreen without an iPhone,
 * the app log's level, the CarPlay data log, and the folders the logs and the screenshots go to.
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
        {/* Its controls work without the GPS; its position drives the GPS car only while the GPS is on (owner, 2026-11-24). */}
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
        {/* The volume and brightness pill over the shared picture (owner, 2026-12-12); nothing to show it on without it */}
        <Row
          label="Overlay indicators"
          title={
            settings.value('bridge.picture') === 'true'
              ? 'Show the volume and the brightness over the shared picture for 2 seconds as they change'
              : 'Turn on Publish as a shared texture first'
          }
        >
          {/* A pill under the top edge or a MacBook's notch on it (owner, 2026-12-12) */}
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
      <Group title="HUD demo" note="On the AltScreen's HUD" />
      {/* Track playback's keys, one per demo: the playing one stops it (owner, 2026-12-02, mock A). */}
      <Row label="Demo" className="track-keys-row">
        <span className="track-keys demos" role="group" aria-label="HUD demos">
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
                {playing ? <StopIcon /> : icons.play}
                {label}
              </button>
            )
          })}
        </span>
      </Row>
    </>
  )
}
