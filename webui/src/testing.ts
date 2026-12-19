// Fakes for the tests: app states, and the key bindings of a fresh input.properties; the backend is fakeBackend.ts.
// Also how the tests find a control: by its data-testid, never by the words it shows (CLAUDE.md).
import { screen } from '@testing-library/react'
import type { AppState, ControlsData, SettingsData } from './api'

/**
 * The element with data-testid [testId], checked to be a [role] the page exposes, so the control stays reachable.
 * Throws rather than calling expect: fakeBackend.ts brings this file into the dev previews, where vitest cannot run.
 */
export function control(testId: string, role: string): HTMLElement {
  const element = screen.getByTestId(testId)
  if (!screen.getAllByRole(role).includes(element)) throw new Error(`${testId} is not a ${role} the page exposes`)
  return element
}

/** Whether the page has no element with data-testid [testId]. */
export function absent(testId: string): boolean {
  return screen.queryByTestId(testId) === null
}

export function appState(overrides: Partial<AppState> = {}): AppState {
  return {
    version: 1,
    settingsVersion: 1,
    platform: 'windows',
    features: ['usbGps', 'gameBridge', 'globalKeyboard', 'location'],
    systemPages: ['bluetooth', 'wifi', 'firewall', 'firewall-rules', 'location', 'apple-devices-app'],
    phase: 'calling',
    screen: 'start',
    error: null,
    knownIphone: false,
    canShowCarPlay: false,
    autoshow: true,
    waiting: false,
    demo: { playing: null, available: true },
    gps: null,
    bufferedAudio: null,
    embedded: true,
    gameDisplay: null,
    uiServer: { port: 7529, configuredPort: 7529, network: false, urls: [] },
    wifi: { ssid: 'Home', security: 'WPA_WPA2', passphraseSet: true },
    reconnectPending: [],
    restartPending: [],
    windows: { altscreen: { available: true, visible: true }, controls: { available: true, visible: true } },
    mainWindow: null,
    altscreenWindow: null,
    altscreenWells: [],
    controlsKeys: false,
    setupDone: true,
    accent: '#52c4ff',
    tint: 'black',
    controlsTint: 'black',
    skin: 'classic',
    theme: 'system',
    updateAvailable: null,
    supportDue: false,
    about: {
      version: null,
      app: { commit: '4e6d50df', date: '2026-10-23' },
      core: { commit: '143f4674', date: '2026-10-21' },
      details: 'ChairPlay 4e6d50df (2026-10-23)\nDiPlay core 143f4674 (2026-10-21)\nWindows 11 24H2 (build 26300)',
    },
    controls: {
      keys: {
        'knob.left': 'Left',
        'knob.right': 'Right',
        'knob.up': 'Up',
        'knob.down': 'Down',
        'knob.next': 'Tab',
        'knob.previous': 'Shift+Tab',
        select: 'Enter',
        back: 'Escape',
        home: 'Home',
        siri: 'S',
        'media.previous': 'F7',
        'media.playpause': 'F8',
        'media.next': 'F9',
        'call.answer': 'F3',
        'call.end': 'F4',
        reconnect: 'Ctrl+R',
        screenshot: 'F12',
        'altscreen.content': 'F11',
        'altscreen.zoom.in': 'Equal',
        'altscreen.zoom.out': 'Minus',
        'altscreen.cards': 'Shift+F11',
        'volume.up': 'Ctrl+Up',
        'volume.down': 'Ctrl+Down',
        'volume.mute': 'Ctrl+M',
        drive: 'F5',
      },
      volume: { level: 60, muted: false },
      altscreen: 'map',
      altHeld: false,
      playing: false,
    },
    setup: {
      mfiFolder: 'C:\\ChairPlay\\offline-mfi',
      mfiPresent: true,
      firewall: 'present',
      firewallCommands: 'netsh advfirewall firewall add rule name="ChairPlay CarPlay inbound"',
      pairedIphone: "Kate's iPhone",
      pcWifi: 'Home',
      settingsFile: 'C:\\ChairPlay\\settings.properties',
    },
    ...overrides,
  }
}

/** [state] with the actions in [keys] bound to other keys; null leaves one unbound. */
export function withKeys(state: AppState, keys: Record<string, string | null>): AppState {
  return { ...state, controls: { ...state.controls!, keys: { ...state.controls!.keys, ...keys } } }
}

/** ControlAction's settings and default keys, in its order. */
const DEFAULT_KEYS: [string, string[]][] = [
  ['key.knob.left', ['Left', 'Pad Left']],
  ['key.knob.right', ['Right', 'Pad Right']],
  ['key.knob.up', ['Up', 'Pad Up']],
  ['key.knob.down', ['Down', 'Pad Down']],
  ['key.knob.next', ['Tab']],
  ['key.knob.previous', ['Shift+Tab']],
  ['key.select', ['Space', 'Pad A']],
  ['key.back', ['Backspace', 'Pad B', 'Mouse Back']],
  ['key.home', ['Home']],
  ['key.media.previous', ['MediaPrevious', 'F7']],
  ['key.media.playpause', ['MediaPlayPause', 'F8']],
  ['key.media.next', ['MediaNext', 'F9']],
  ['key.call.answer', ['F3']],
  ['key.call.end', ['F4']],
  ['key.siri', ['S']],
  ['key.maps', []],
  ['key.media.screen', []],
  ['key.phone', []],
  ['key.settings', ['F1']],
  ['key.altscreen.window', []],
  ['key.controls', ['F2']],
  ['key.reconnect', ['Ctrl+R']],
  ['key.screenshot', ['F12']],
  ['key.fullscreen', ['F']],
  ['key.altscreen.content', ['F11']],
  ['key.altscreen.zoom.in', ['Equal', 'Shift+Equal', 'KP_Add', 'Pad RB']],
  ['key.altscreen.zoom.out', ['Minus', 'KP_Subtract', 'Pad LB']],
  ['key.altscreen.cards', ['Shift+F11']],
  ['key.volume.up', ['Ctrl+Up']],
  ['key.volume.down', ['Ctrl+Down']],
  ['key.volume.mute', ['Ctrl+M']],
  ['key.brightness.up', []],
  ['key.brightness.down', []],
  ['key.drive', ['F5']],
  ['key.gauges', ['Shift+F10']],
  ['key.gauges.show', ['F10']],
  ['key.car.screen', []],
  ['key.head', []],
  ['key.cursor', []],
  ['key.cursor.tap', []],
  ['key.cursor.move', []],
  ['key.throttle', ['Up', 'Pad RT']],
  ['key.brake', ['Down', 'Pad LT']],
  ['key.steer.left', ['Left']],
  ['key.steer.right', ['Right']],
  ['key.steering', ['Pad LeftX']],
]

/** The bindings as a fresh input.properties has them. */
/** The keys each action has whatever the file says, as the app reports them. */
const FIXED_KEYS: Record<string, string[]> = {
  'key.media.previous': ['MediaPrevious'],
  'key.media.playpause': ['MediaPlayPause'],
  'key.media.next': ['MediaNext'],
}

/** The actions that take only an axis, as the app reports them. */
const ANALOG_ACTIONS = ['key.steering', 'key.cursor.move']

export function controlsData(): ControlsData {
  return {
    actions: Object.fromEntries(
      DEFAULT_KEYS.map(([key, keys]) => [
        key,
        {
          keys: [...keys],
          defaults: [...keys],
          fixed: FIXED_KEYS[key] ?? [],
          ...(FIXED_KEYS[key] && { fixedReason: 'Fixed' }),
          analog: ANALOG_ACTIONS.includes(key),
        },
      ]),
    ),
    settings: {
      'wheel.action': 'knob',
      'wheel.invert': 'false',
      'wheel.notches.per.step': '1',
      'global.enabled': 'false',
      'global.joysticks': 'false',
      'held.screen.lock': 'true',
    },
  }
}

/** The settings FakeBackend starts with. */
export function settingsData(): SettingsData {
  return {
    values: {
      'wifi.ssid': 'Home',
      'wifi.security': 'WPA_WPA2',
      'ui.autoconnect': 'true',
      'ui.autoshow': 'true',
      'altscreen.enabled': 'false',
      'window.width': '',
      'window.height': '',
      'altscreen.width': '1440',
      'altscreen.height': '540',
    },
    passphraseSet: true,
    applies: {
      'audio.music.mode': 'reconnect',
      'wifi.ssid': 'reconnect',
      'wifi.passphrase': 'reconnect',
      'wifi.security': 'reconnect',
      'ui.autoconnect': 'restart',
      'ui.autoshow': 'now',
      'device.name': 'restart',
      'iphone.address': 'restart',
      'iphone.join.seconds': 'restart',
      'ui.port': 'restart',
      'ui.network': 'restart',
      'altscreen.enabled': 'restart',
      'window.width': 'restart',
      'window.height': 'restart',
      'altscreen.width': 'restart',
      'altscreen.height': 'restart',
      'log.carplay.data': 'restart',
    },
    display: { width: 1280, height: 720 },
    audio: {
      outputs: ['Speakers (Realtek Audio)', 'Headphones (USB Audio)'],
      inputs: ['Microphone (Realtek Audio)'],
      defaultOutput: 'Speakers (Realtek(R) Audio)',
      defaultInput: 'Microphone (Realtek(R) Audio)',
    },
  }
}
