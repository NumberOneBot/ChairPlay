import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { AppState, Backend } from './api'
import { icons } from './controlsIcons'
import { useKeysToApp } from './shell/useKeysToApp'

/** Key names as Windows writes them: input.properties says Escape, Equal and KP_Add for Esc, = and Num +. */
const KEY_LABELS: Record<string, string> = {
  escape: 'Esc',
  equal: '=',
  minus: '−',
  kp_add: 'Num +',
  kp_subtract: 'Num −',
  kp_enter: 'Num Enter',
  kp_multiply: 'Num *',
  kp_divide: 'Num /',
  kp_decimal: 'Num .',
  pageup: 'Page Up',
  pagedown: 'Page Down',
  backspace: 'Backspace',
  capslock: 'Caps Lock',
  printscreen: 'Print Screen',
  ctrl: 'Ctrl',
  shift: 'Shift',
  alt: 'Alt',
  scrolllock: 'Scroll Lock',
  numlock: 'Num Lock',
  leftbracket: '[',
  rightbracket: ']',
  backslash: '\\',
  semicolon: ';',
  apostrophe: "'",
  comma: ',',
  period: '.',
  slash: '/',
  graveaccent: '`',
  kp_equal: 'Num =',
  mediaprevious: 'Media: Previous',
  mediaplaypause: 'Media: Play/Pause',
  medianext: 'Media: Next',
}

export function keyLabel(name: string): string {
  return name
    .split('+')
    .map((part) => {
      const trimmed = part.trim()
      const lower = trimmed.toLowerCase()
      if (KEY_LABELS[lower]) return KEY_LABELS[lower]
      if (/^kp_\d$/.test(lower)) return `Num ${lower.slice(3)}`
      return trimmed.charAt(0).toUpperCase() + trimmed.slice(1)
    })
    .join('+')
}

/** Each button's tooltip, worded as on the Input page (keyGroups.ts); the bound key follows it. */
const TIPS: Record<string, string> = {
  'altscreen.zoom.out': 'Zoom the AltScreen map out',
  'altscreen.zoom.in': 'Zoom the AltScreen map in',
  'knob.previous': 'Turn the knob a step back',
  'knob.next': 'Turn the knob a step forward',
  'knob.up': 'Tilt the knob up',
  'knob.down': 'Tilt the knob down',
  'knob.left': 'Tilt the knob left',
  'knob.right': 'Tilt the knob right',
  select: 'Press the knob',
  maps: "Open CarPlay's navigation app",
  'media.screen': "Open CarPlay's Now Playing",
  phone: "Open CarPlay's Phone app",
  back: 'Go back',
  home: "Go to CarPlay's home screen",
  siri: 'Ask Siri',
  'media.previous': 'Play the previous track',
  'media.playpause': 'Play or pause',
  'media.next': 'Play the next track',
  'volume.down': 'Turn the volume down',
  'volume.mute': 'Mute or unmute',
  'volume.up': 'Turn the volume up',
  'call.answer': 'Answer the call',
  'call.end': 'End the call',
}

interface Shared {
  backend: Backend
  keys: Record<string, string | null>
  showKeys: boolean
  /** Actions a key, gamepad or wheel holds; their buttons show the hover look, not the pointer's pressed one. */
  held: string[]
}

/**
 * A button that holds its control while the pointer holds it, as a key does.
 *
 * It goes down on the press and up on the release, wherever the pointer goes meanwhile. Its key shows while Alt is held.
 */
function Key(
  props: Shared & {
    action: string
    label: string
    icon: ReactNode
    /** Shown under the icon; none for the media and volume keys, whose icons say it. */
    text?: string
    className?: string
    disabled?: boolean
    /** The tooltip while disabled: what enables it. */
    disabledTitle?: string
    pressed?: boolean
    /** Lights the Siri key's icon while Siri listens. */
    listening?: boolean
  },
) {
  const held = useRef(false)
  const [down, setDown] = useState(false)
  const key = props.keys[props.action]
  const tip = TIPS[props.action] ?? props.label
  const release = () => {
    if (!held.current) return
    held.current = false
    setDown(false)
    void props.backend.control(props.action, false)
  }
  return (
    <button
      type="button"
      className={`key ${props.className ?? ''} ${down ? 'down' : ''} ${props.held.includes(props.action) ? 'key-held' : ''}`}
      aria-label={props.label}
      data-testid={`control-${props.action}`}
      aria-pressed={props.pressed}
      data-listening={props.listening || undefined}
      title={
        props.disabled && props.disabledTitle
          ? props.disabledTitle
          : key
            ? `${tip} (${keyLabel(key)})`
            : tip
      }
      disabled={props.disabled}
      onPointerDown={(event) => {
        if (props.disabled || held.current) return
        held.current = true
        setDown(true)
        event.currentTarget.setPointerCapture?.(event.pointerId)
        void props.backend.control(props.action, true)
      }}
      onPointerUp={release}
      onPointerCancel={release}
      onLostPointerCapture={release}
    >
      {props.icon}
      {props.text && <span>{props.text}</span>}
      {/* Laid over the top-right corner so nothing on the button moves when the keys show */}
      {props.showKeys && key && (
        <small className="kb" data-testid={`control-${props.action}-key`}>
          {keyLabel(key)}
        </small>
      )}
    </button>
  )
}

/**
 * The knob as a round pad; the mouse wheel over it turns it.
 *
 *  - Select in the middle, a tilt in each quarter around it;
 *  - the AltScreen's zoom on the top corners, enabled only while an AltScreen map is on screen;
 *  - the turns on the bottom corners.
 */
function Knob(props: Shared & { onTurn: (forward: boolean) => void; zoom: boolean }) {
  const part = (action: string, label: string, icon: ReactNode, place: string, disabled = false) => (
    <Key
      {...props}
      action={action}
      label={label}
      icon={icon}
      className={place}
      disabled={disabled}
      disabledTitle="Show Map or Map + card on the AltScreen to zoom its map"
    />
  )
  return (
    <div
      className="knob"
      role="group"
      aria-label="Knob"
      data-testid="knob"
      onWheel={(event) => {
        if (event.deltaY !== 0) props.onTurn(event.deltaY > 0)
      }}
    >
      <span className="ring" />
      {part('altscreen.zoom.out', 'Zoom out', icons.zoomOut, 'wing wing-top-left', !props.zoom)}
      {part('altscreen.zoom.in', 'Zoom in', icons.zoomIn, 'wing wing-top-right', !props.zoom)}
      {part('knob.previous', 'Turn back', icons.turnBack, 'wing wing-bottom-left turn-back')}
      {part('knob.next', 'Turn forward', icons.turnForward, 'wing wing-bottom-right turn-forward')}
      {part('knob.up', 'Tilt up', icons.up, 'tilt tilt-up')}
      {part('knob.down', 'Tilt down', icons.down, 'tilt tilt-down')}
      {part('knob.left', 'Tilt left', icons.left, 'tilt tilt-left')}
      {part('knob.right', 'Tilt right', icons.right, 'tilt tilt-right')}
      <Key {...props} action="select" label="Select" icon={null} text="Select" className="select" />
    </div>
  )
}

/**
 * The controls window's page (sized in AppWindows.kt): the knob, then the CarPlay, media, volume, and call keys.
 *
 * A press reaches the app at once. The window keeps the keyboard, so keys work as in the main window.
 * Holding Alt there or here shows each button its key.
 */
export function ControlsScreen({ state, backend }: { state: AppState; backend: Backend }) {
  const controls = state.controls
  const [altHere, setAltHere] = useState(false)
  // A click gives the page the keyboard, so every key goes on to the app as over the window.
  useKeysToApp(backend, true)

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Alt') setAltHere(event.type === 'keydown')
    }
    const onBlur = () => setAltHere(false)
    window.addEventListener('keydown', onKey)
    window.addEventListener('keyup', onKey)
    window.addEventListener('blur', onBlur)
    return () => {
      window.removeEventListener('keydown', onKey)
      window.removeEventListener('keyup', onKey)
      window.removeEventListener('blur', onBlur)
    }
  }, [])

  const shared: Shared = {
    backend,
    keys: controls?.keys ?? {},
    showKeys: Boolean(controls?.altHeld || altHere || state.controlsKeys),
    held: controls?.held ?? [],
  }
  // Only an AltScreen on screen showing Map or Map + card has a map to zoom.
  const view = controls?.altscreen ?? null
  const altOn =
    (view === 'map' || view === 'map-card') &&
    state.windows.altscreen.available &&
    state.windows.altscreen.visible &&
    state.canShowCarPlay
  const turn = (forward: boolean) => {
    const action = forward ? 'knob.next' : 'knob.previous'
    void backend.control(action, true)
    void backend.control(action, false)
  }

  return (
    <div className="controls-screen">
      <Knob {...shared} onTurn={turn} zoom={altOn} />
      <div className="key-rows">
        {/* Like a car's NAV, MEDIA and PHONE keys: they open CarPlay's navigation, Now Playing, and Phone */}
        <div className="key-row three">
          <Key {...shared} action="maps" label="Maps" icon={icons.maps} text="Maps" />
          <Key {...shared} action="media.screen" label="Media" icon={icons.media} text="Media" />
          <Key {...shared} action="phone" label="Phone" icon={icons.phone} text="Phone" />
        </div>
        <div className="key-row three">
          <Key {...shared} action="back" label="Back" icon={icons.back} text="Back" />
          <Key {...shared} action="home" label="Home" icon={icons.home} text="Home" />
          <Key
            {...shared}
            action="siri"
            label="Siri"
            icon={icons.siri}
            text="Siri"
            listening={controls?.voiceListening}
          />
        </div>
        <div className="key-row three">
          <Key {...shared} action="media.previous" label="Previous track" icon={icons.previous} />
          <Key
            {...shared}
            action="media.playpause"
            label="Play or pause"
            icon={controls?.playing ? icons.pause : icons.play}
          />
          <Key {...shared} action="media.next" label="Next track" icon={icons.next} />
        </div>
        <div className="key-row three">
          <Key {...shared} action="volume.down" label="Volume down" icon={icons.volumeDown} />
          <Key
            {...shared}
            action="volume.mute"
            label="Mute"
            icon={icons.mute}
            pressed={controls?.volume.muted ?? false}
          />
          <Key {...shared} action="volume.up" label="Volume up" icon={icons.volumeUp} />
        </div>
        <div className="key-row two">
          <Key {...shared} action="call.answer" label="Answer" icon={icons.answer} text="Answer" className="answer" />
          <Key {...shared} action="call.end" label="End" icon={icons.end} text="End" className="end" />
        </div>
      </div>
    </div>
  )
}
