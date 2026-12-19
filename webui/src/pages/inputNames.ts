// A non-key input as input.properties names it ("Pad A", "Pad LeftX+", "Joy <guid> Button 5") and how the page shows it.
import { keyLabel } from '../ControlsScreen'

export interface InputLook {
  /** The device before the name; none for a key. */
  device: 'pad' | 'wheel' | 'mouse' | null
  text: string
  title: string
}

const BUTTONS: Record<string, [string, string]> = {
  Left: ['D-pad left', 'D-pad left'],
  Right: ['D-pad right', 'D-pad right'],
  Up: ['D-pad up', 'D-pad up'],
  Down: ['D-pad down', 'D-pad down'],
  LB: ['LB', 'Left bumper'],
  RB: ['RB', 'Right bumper'],
  LT: ['LT', 'Left trigger'],
  RT: ['RT', 'Right trigger'],
  Back: ['View', 'View button (Back, Share, or Create on other gamepads)'],
  Start: ['Menu', 'Menu button (Start or Options on other gamepads)'],
  LS: ['LS', 'Left stick pressed'],
  RS: ['RS', 'Right stick pressed'],
}

/** [axis] is X or Y; the sign is the direction (GLFW's Y grows downward). */
const STICK_ARROWS: Record<string, [string, string]> = {
  '+X': ['→', 'right'],
  '-X': ['←', 'left'],
  '+Y': ['↓', 'down'],
  '-Y': ['↑', 'up'],
}

function pad(rest: string): InputLook {
  // A whole stick, both its axes, as the cockpit cursor's Move binds it.
  const whole = /^(Left|Right)Stick$/.exec(rest)
  if (whole) return { device: 'pad', text: `${whole[1]} stick`, title: `Gamepad: ${whole[1].toLowerCase()} stick` }
  const stick = /^(Left|Right)([XY])([+-]?)$/.exec(rest)
  if (stick) {
    const [, side, axis, sign] = stick
    const name = `${side} stick`
    const lower = name.toLowerCase()
    if (!sign) {
      return {
        device: 'pad',
        text: `${name} ${axis === 'X' ? '↔' : '↕'}`,
        title: `Gamepad: ${lower}, ${axis === 'X' ? 'left and right' : 'up and down'}`,
      }
    }
    const [arrow, word] = STICK_ARROWS[`${sign}${axis}`]
    return { device: 'pad', text: `${name} ${arrow}`, title: `Gamepad: ${lower} pushed ${word}` }
  }
  const [text, title] = BUTTONS[rest] ?? [rest, rest]
  return { device: 'pad', text, title: `Gamepad: ${title}` }
}

/**
 * The name of a device for a chip: without its first word (the vendor), without parenthesised parts and without
 * everything from " for " on; then the first word left that holds a digit, else the last.
 */
export function shortDeviceName(name: string): string {
  const words = name
    .replace(/\([^)]*\)/g, ' ')
    .split(' for ')[0]
    .trim()
    .split(/\s+/)
  const rest = words.length > 1 ? words.slice(1) : words
  return rest.find((word) => /\d/.test(word)) ?? rest[rest.length - 1]
}

/** A device that is not plugged in, by its USB vendor and product IDs (little-endian in the GUID); else the GUID. */
export function usbId(guid: string): string {
  if (!/^[0-9a-fA-F]{32}$/.test(guid)) return guid
  const swapped = (at: number) => (guid.slice(at + 2, at + 4) + guid.slice(at, at + 2)).toLowerCase()
  return `${swapped(8)}:${swapped(16)}`
}

function joy(guid: string, rest: string, devices: Record<string, string>): InputLook | null {
  const full = devices[guid]
  const short = full ? shortDeviceName(full) : usbId(guid)
  const label = full ?? guid
  let match = /^Button (\d+)$/.exec(rest)
  if (match) return { device: 'wheel', text: `${short} · ${match[1]}`, title: `${label}: button ${match[1]}` }
  match = /^Hat (\d+) (\w+)$/.exec(rest)
  if (match) {
    const direction = match[2].toLowerCase()
    return { device: 'wheel', text: `${short} · Hat ${match[1]} ${direction}`, title: `${label}: hat ${match[1]} ${direction}` }
  }
  match = /^Axis (\d+)([+-]?)(?: rest -?\d+)?$/.exec(rest)
  if (match) return { device: 'wheel', text: `${short} · Axis ${match[1]}${match[2]}`, title: `${label}: axis ${match[1]}${match[2]}` }
  return null
}

/**
 * [name] as the whole axis when it is one side of a centered axis, such as a stick or a wheel.
 * On Steering a side steers toward itself only. Anything else, such as a pedal resting at an end, stays as it is.
 */
export function wholeAxis(name: string): string {
  return name.replace(/^(Pad (?:Left|Right)[XY])[+-]$/, '$1').replace(/^(Joy \S+ Axis \d+)[+-]( rest 0)$/, '$1$2')
}

/** Whether [name] is a stick, trigger, or joystick axis, as the app's InputNames reads one. */
export function isAxis(name: string): boolean {
  return /^Pad (?:LT|RT|(?:Left|Right)[XY][+-]?)$/.test(name) || /^Joy \S+ Axis \d+/.test(name)
}

/** How the page shows [name]: a keyboard key gets no device; a name the page cannot read shows as it is. */
export function inputLook(name: string, devices: Record<string, string> = {}): InputLook {
  const look = bareLook(name, devices)
  const hint = 'Click to press another input; right-click or Delete to remove it'
  return { ...look, title: look.device ? `${look.title}. ${hint}` : hint }
}

function bareLook(name: string, devices: Record<string, string>): InputLook {
  const mouse = /^Mouse (\S+)$/.exec(name)
  if (mouse) return { device: 'mouse', text: mouse[1], title: `Mouse: ${mouse[1].toLowerCase()} button` }
  const gamepad = /^Pad (\S+)$/.exec(name)
  if (gamepad) return pad(gamepad[1])
  const wheel = /^Joy (\S+) (.+)$/.exec(name)
  if (wheel) {
    const look = joy(wheel[1], wheel[2], devices)
    if (look) return look
    return { device: 'wheel', text: name, title: name }
  }
  return { device: null, text: keyLabel(name), title: '' }
}
