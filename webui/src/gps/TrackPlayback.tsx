import type { Backend } from '../api'
import type { GpsOutput } from '../gpsApi'
import { Group, Row } from '../shell/controls'
import { Select } from '../shell/fields'
import { NoticeBlock, useLiveNotices } from './GpsNotices'
import { ChevronIcon, ForwardIcon, PauseIcon, PlayIcon, RewindIcon, SpeedIcon, StopIcon, TrackIcon } from './icons'
import { TRACK_SPEEDS, type TrackAction, type TrackSeek, type TrackState } from './trackApi'
import { seekOff, stopOff, trackHeld } from './trackRules'

/** A seek key's tooltip and label under its icon. */
const SEEKS: Record<TrackSeek, [string, string]> = {
  'back-60': ['Seek backward 1 minute', '1 min'],
  'back-10': ['Seek backward 10 seconds', '10 s'],
  'forward-10': ['Seek forward 10 seconds', '10 s'],
  'forward-60': ['Seek forward 1 minute', '1 min'],
}

function SeekKey({ seek, track, held, send }: {
  seek: TrackSeek
  track: TrackState
  held: string | null
  send: (action: TrackAction) => void
}) {
  const [title, label] = SEEKS[seek]
  return (
    <button
      type="button"
      className="key"
      title={held ?? title}
      aria-label={title}
      data-testid={`track-${seek}`}
      disabled={held !== null || seekOff(track, seek)}
      onClick={() => send(seek)}
    >
      {seek.startsWith('back') ? <RewindIcon /> : <ForwardIcon />}
      {label}
    </button>
  )
}

const SPEED_CHOICES = TRACK_SPEEDS.map((pace) => [String(pace), `×${pace}`] as const)

/** The speed key: a dial over the pace, with an invisible drop-down list on top that opens on a press. */
function SpeedKey({ track, held, send }: {
  track: TrackState
  held: string | null
  send: (action: TrackAction) => void
}) {
  return (
    <label className="key speed" title={held ?? 'Change the playback speed'}>
      <span className="glyphs">
        <SpeedIcon />
        <ChevronIcon />
      </span>
      <span className="pace">×{track.speed}</span>
      <Select
        label="Playback speed"
        testId="track-speed"
        disabled={held !== null}
        value={String(track.speed)}
        options={SPEED_CHOICES}
        onChange={(pace) => send(`speed-${pace}` as TrackAction)}
      />
    </label>
  )
}

const two = (value: number) => String(Math.floor(value)).padStart(2, '0')

/** [seconds] as m:ss, or h:mm:ss when [hours]. */
function clock(seconds: number, hours: boolean): string {
  const whole = Math.max(0, Math.floor(seconds))
  return hours
    ? `${Math.floor(whole / 3600)}:${two((whole % 3600) / 60)}:${two(whole % 60)}`
    : `${Math.floor(whole / 60)}:${two(whole % 60)}`
}

/** The line under the file's name: where the player is, the recording's length, and its distance when known. */
function recordingLine(track: TrackState): string {
  const hours = track.duration >= 3600
  const distance = track.distanceKm === undefined ? null : `${track.distanceKm.toFixed(2)} km`
  return [`${clock(track.time, hours)} / ${clock(track.duration, hours)}`, distance].filter(Boolean).join(' · ')
}

/**
 * The GPS page's Track playback section: plays a recorded GPX or VBO track as the car's route.
 *
 * Open… asks the app for the Windows Open dialog; the loaded recording and the player's place come back as state.
 * The section shows only for a ready USB GPS (usbGpsReady), and waits as a whole while simulation is off.
 * A file it could not play is reported here, under the header, rather than at the top of the page.
 */
export function TrackPlayback({
  output,
  track,
  backend,
}: {
  output: GpsOutput
  track: TrackState | null
  backend: Backend
}) {
  const held = trackHeld(output)
  const notices = useLiveNotices(output.notices).filter(({ code }) => code === 'track-unreadable')
  const send = (action: TrackAction) => void backend.track(action)
  const playing = track?.phase === 'playing'
  // The key's accessible name stays its action; the tooltip says why it waits.
  const playName = playing ? 'Pause the recording' : 'Play the recording'
  return (
    <section
      aria-label="Track playback"
      data-testid="track-section"
      className={held ? 'track-playback held' : 'track-playback'}
      inert={held !== null}
      title={held ?? undefined}
    >
      <Group title="Track playback" note="GPX, VBO" />
      {notices.map((notice) => (
        <NoticeBlock key={notice.id} notice={notice} />
      ))}
      <Row className="track-open-row">
        <button
          type="button"
          className="btn small"
          title="Open a recording"
          data-testid="track-open"
          disabled={held !== null}
          onClick={() => send('open')}
        >
          <TrackIcon />
          Open…
        </button>
      </Row>
      <Row label="Recording" className="track-file-row">
        <div className="track-file">
          <span className="track-file-name">{track ? track.name : 'No recording selected'}</span>
          {track && <output className="track-meta track-time">{recordingLine(track)}</output>}
        </div>
      </Row>
      {track && (
        <Row label="Playback" className="track-keys-row">
          <span className="track-keys" role="group" aria-label="Playback controls">
            <SeekKey seek="back-60" track={track} held={held} send={send} />
            <SeekKey seek="back-10" track={track} held={held} send={send} />
            <button
              type="button"
              className="key lead"
              title={held ?? playName}
              aria-label={playName}
              data-testid="track-play"
              disabled={held !== null}
              onClick={() => send(playing ? 'pause' : 'play')}
            >
              {playing ? <PauseIcon /> : <PlayIcon />}
            </button>
            <button
              type="button"
              className="key"
              title="Stop and go back to the start"
              aria-label="Stop and go back to the start"
              data-testid="track-stop"
              disabled={held !== null || stopOff(track)}
              onClick={() => send('stop')}
            >
              <StopIcon />
            </button>
            <SeekKey seek="forward-10" track={track} held={held} send={send} />
            <SeekKey seek="forward-60" track={track} held={held} send={send} />
            <SpeedKey track={track} held={held} send={send} />
          </span>
        </Row>
      )}
    </section>
  )
}
