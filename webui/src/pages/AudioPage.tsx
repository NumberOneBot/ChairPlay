import type { AppState, Backend } from '../api'
import { Group, Row, Segmented, Slider, Switch, type Choice } from '../shell/controls'
import { Select } from '../shell/fields'
import type { Settings } from '../shell/useSettings'
import { Changed, parts, pendingOf } from './parts'
import { t } from '../i18n/texts'

/**
 * A device list: the Windows default first, then the devices Java Sound lists. A saved device the list lacks (one
 * unplugged, or a part of a name written in the file) stays as chosen, marked as not found.
 */
function deviceChoices(devices: readonly string[], saved: string): Choice[] {
  const choices: Choice[] = [['default', t('audio.systemDefault')], ...devices.map((name): Choice => [name, name])]
  if (saved && saved !== 'default' && !devices.includes(saved)) choices.push([saved, `${saved} (not found)`])
  return choices
}

/**
 * The Audio page: volume, output and microphone devices, music fades, and how low prompts put the music.
 */
export function AudioPage({ state, backend, settings }: { state: AppState; backend: Backend; settings: Settings }) {
  const { value, save, data } = settings
  const pending = pendingOf(state)
  const { field, note } = parts(settings, pending)
  const mode = value('audio.music.mode') || 'buffered'
  const buffered = mode !== 'standard'
  const devices = data?.audio ?? { outputs: [], inputs: [] }
  // Under Windows default, the device it stands for now: a name of any length wraps there, where the list would cut it.
  const device = (key: string, label: string, names: readonly string[], current: string | null | undefined, uses: string) => (
    <>
      <Row label={label}>
        <Select
          label={label}
          className="w280"
          value={value(key) || 'default'}
          options={deviceChoices(names, value(key))}
          onChange={(chosen) => save({ [key]: chosen })}
        />
        <Changed keys={[key]} pending={pending} />
        {settings.error(key) && <span className="errtext">{settings.error(key)}</span>}
      </Row>
      {(value(key) || 'default') === 'default' && current && (
        <Row className="hint-row">
          <span className="hint">{`${uses} ${current}`}</span>
        </Row>
      )}
    </>
  )
  const volume = state.controls?.volume
  const iPhoneDuck = value('audio.duck.iphone') !== 'false'
  const boostTitle = value('audio.loudness') === 'true' ? undefined : 'Turn on Loudness first'
  return (
    <>
      <Group title="Devices" note={note(['audio.output', 'audio.input', 'audio.echo.cancellation'])} />
      {device('audio.output', 'Output', devices.outputs, devices.defaultOutput, 'Plays on')}
      {volume && (
        <Row
          label="Volume"
          title={t('audio.volume')}
        >
          <Slider
            label="Volume"
            value={volume.level}
            idle={volume.muted ? 'Muted' : undefined}
            onChange={(level) => backend.volume(level)}
          />
        </Row>
      )}
      <Row
        label="Prompts and alerts"
        title="How loud notification sounds, navigation prompts, and taps play: the iPhone sends them on one stream"
      >
        <Slider
          label="Prompts and alerts"
          testId="audio-alt-volume"
          step={5}
          value={Number(value('audio.alt.volume') || '100')}
          onRelease={(level) => save({ 'audio.alt.volume': String(level) })}
        />
        <Changed keys={['audio.alt.volume']} pending={pending} />
      </Row>
      <Row className="hint-row">
        <span className="hint">Percent of the volume above</span>
      </Row>
      {device('audio.input', 'Microphone', devices.inputs, devices.defaultInput, 'Records from')}
      <Row>
        <Switch
          label="Echo cancellation"
          checked={value('audio.echo.cancellation') === 'true'}
          onChange={(checked) => save({ 'audio.echo.cancellation': String(checked) })}
        />
        <span className="exp">Experimental</span>
        <Changed keys={['audio.echo.cancellation']} pending={pending} />
      </Row>
      <Row className="hint-row">
        <span className="hint">For calls through speakers rather than headphones</span>
      </Row>
      <Group title="Music" note="Mode applies at the next connection" />
      <Row
        label="Playback mode"
        title="Buffered playback lets supported iPhone apps send music ahead to cover Wi-Fi gaps"
      >
        <Segmented
          label="Playback mode"
          value={mode}
          options={[
            ['buffered', 'Buffered'],
            ['standard', 'Standard'],
          ]}
          onChange={(selected) => save({ 'audio.music.mode': selected })}
        />
        <Changed keys={['audio.music.mode']} pending={pending} />
        {settings.error('audio.music.mode') && <span className="errtext">{settings.error('audio.music.mode')}</span>}
      </Row>
      {buffered || state.bufferedAudio ? (
        <Row label="Buffer" title="Unplayed audio in the receiver and output queue">
          <span className="buffer-status" role="status" aria-label="Buffered playback" aria-live="off">
            {state.bufferedAudio
              ? { loading: 'Loading', playing: 'Playing', paused: 'Paused', empty: 'Empty' }[state.bufferedAudio.state]
              : 'No stream'}
            {' · '}
            {(state.bufferedAudio?.seconds ?? 0).toFixed(1)} s{' · '}
            {((state.bufferedAudio?.bytes ?? 0) / 1024).toFixed(1)} KB
            {state.bufferedAudio?.spatial && ' · Spatial'}
            {state.bufferedAudio?.multichannelOutput === 'surround' && ' · 5.1'}
            {state.bufferedAudio?.multichannelOutput === 'downmix' && ' · 5.1 → stereo'}
          </span>
        </Row>
      ) : (
        <Row
          label="Startup silence"
          title="How long each new standard music stream stays silent before the volume rises"
        >
          {field('audio.start.silence.ms', 'Startup silence', '2000')}
          <span className="unit">ms</span>
        </Row>
      )}
      <Row
        label="Volume fade"
        title="How long standard music streams take to rise after the pause, and all streams take to fade out as CarPlay disconnects or ChairPlay closes"
      >
        {field('audio.start.fade.ms', 'Volume fade', '800')}
        <span className="unit">ms</span>
      </Row>
      <Row label="Loudness" htmlFor="audio-loudness" title="The quieter the music, the stronger the boost">
        <Switch
          id="audio-loudness"
          testId="audio-loudness"
          checked={value('audio.loudness') === 'true'}
          onChange={(checked) => save({ 'audio.loudness': String(checked) })}
        />
        <Changed keys={['audio.loudness']} pending={pending} />
      </Row>
      <Row className="hint-row">
        <span className="hint">Brings back the bass and treble the ear loses at low volume</span>
      </Row>
      <Row>
        <Segmented
          label="Loudness boosts"
          testId="audio-loudness-treble"
          disabled={value('audio.loudness') !== 'true'}
          value={value('audio.loudness.treble') === 'false' ? 'false' : 'true'}
          options={[
            ['true', 'Bass + treble', boostTitle],
            ['false', 'Bass', boostTitle],
          ]}
          onChange={(treble) => save({ 'audio.loudness.treble': treble })}
        />
        <Changed keys={['audio.loudness.treble']} pending={pending} />
      </Row>
      <Group title="Navigation prompts" note="From the next prompt" />
      <Row title="Use the level the iPhone sends with a prompt; Music at applies when it sends none">
        <Switch
          label="Prefer iPhone ducking level"
          testId="audio-duck-iphone"
          checked={iPhoneDuck}
          onChange={(checked) => save({ 'audio.duck.iphone': String(checked) })}
        />
        <Changed keys={['audio.duck.iphone']} pending={pending} />
      </Row>
      <Row
        label="Music at"
        title={
          iPhoneDuck
            ? 'Turn off Prefer iPhone ducking level first'
            : "How loud the music stays under a prompt: -14 dB, Apple's own, is a fifth of its volume"
        }
      >
        {/* The iPhone sends its level with every prompt, so the level set waits while the iPhone's is preferred */}
        <Slider
          label="Music at"
          testId="audio-duck-db"
          disabled={iPhoneDuck}
          min={-30}
          max={0}
          marks={15}
          value={Number(value('audio.duck.db') || '-14')}
          format={(level) => `${level < 0 ? '−' : ''}${Math.abs(level)} dB`}
          onRelease={(level) => save({ 'audio.duck.db': String(level) })}
        />
        <Changed keys={['audio.duck.db']} pending={pending} />
      </Row>
    </>
  )
}
