// The app's API (UiServer.kt): what it sends and takes, and what the screens need from it; the client is apiClient.ts.
import type { TrackAction, TrackState } from './gps/trackApi'
import type { GpsBackend, GpsOutput, UsbSetupView } from './gpsApi'
import type { PlatformState } from './i18n/platform'
import type { InputBackend } from './inputApi'
import type { SupportBackend, SupportState } from './supportApi'

export type Phase = 'setup' | 'idle' | 'starting' | 'calling' | 'joining' | 'active' | 'retrying'
export type Screen = 'start' | 'settings' | 'carplay'
/**
 * Whether Windows Firewall lets the iPhone in; 'off' when it is off for the networks the PC is on; 'partial' when our
 * rule lets the iPhone in but, with ui.network on, does not open the settings' port to other devices.
 */
export type Firewall = 'present' | 'missing' | 'partial' | 'blocked' | 'unknown' | 'off'
export type Applies = 'now' | 'reconnect' | 'restart'
/** The app's windows besides the main one: the AltScreen and the on-screen car controls. */
export type WindowName = 'altscreen' | 'controls'
/** A key going down, repeating while held, or coming up. */
export type KeyPhase = 'press' | 'repeat' | 'release'

/** What the AltScreen shows (AltscreenContent in DesktopConfig.kt). */
export type AltscreenContent = 'hud' | 'map' | 'map-card' | 'card'

/** The Windows pages, folder, and web pages a link can open (UiController.PLACES). */
/**
 * The demos the Experiments page plays on the AltScreen: the HUD's made-up route and lanes switching under one maneuver,
 * and the gauges run up and down.
 */
export type DemoKind = 'maneuvers' | 'lanes' | 'gauges'

export type WindowsPlace =
  | 'bluetooth'
  | 'wifi'
  | 'firewall'
  | 'firewall-rules'
  | 'mfi-folder'
  | 'issues'
  | 'discussions'
  | 'pull-requests'
  | 'author'
  | 'buy-me-a-coffee'
  | 'source'
  | 'releases'
  | 'latest-release'
  | 'notices'
  | 'location'
  | 'diplay'
  | 'xcertplay'
  | 'livi'
  | 'rgi'
  | 'logs'
  | 'screenshots'
  | 'developer-tools'
  | 'apple-devices'
  | 'apple-devices-app'

/** What the controls window shows beside its buttons (UiControls in Main.kt). */
export interface ControlsState {
  /** Each action's first key as input.properties names it, by its name there without "key."; null when unbound. */
  keys: Record<string, string | null>
  volume: { level: number; muted: boolean }
  /** What the AltScreen shows; null without an AltScreen. */
  altscreen: AltscreenContent | null
  /** Alt is held in one of ChairPlay's windows: the buttons show their keys. */
  altHeld: boolean
  /** The actions a key, gamepad or wheel holds now: their buttons show their hover look. */
  held?: string[]
  globalKeyboard?: { enabled: boolean; error: string | null }
  /** global.joysticks as saved: its own input switches it from any app, so the Input page follows this. */
  globalJoysticks?: boolean
  /** The iPhone plays (its now playing says so): the play/pause button shows pause. */
  playing: boolean
}

/** A window's client area, the picture it shows, and the smallest it gets, in screen pixels, for Actual size. */
export interface WindowSizes {
  width: number
  height: number
  pictureWidth: number
  pictureHeight: number
  minWidth: number
  minHeight: number
}

/** A window that has an Actual size. */
export type PictureWindow = 'main' | 'altscreen'

/** A commit by its short id and the day it was made. */
export interface BuildCommit {
  commit: string
  date: string
}

/** The GPS car as the GPS page shows it, and what the iPhone takes from it. */
export interface GpsState {
  /** Latitude and longitude; null until the car has a start. */
  position: [number, number] | null
  /** Degrees, 0 north, 90 east. */
  heading: number
  /** km/h. */
  speed: number
  rpm: number
  /** 'D1' to 'D5', or 'R'. */
  gear: string
  /** The pedals, from 0 to 1. */
  throttle: number
  brake: number
  /** Drive mode: the arrows drive the car. */
  keyboard: boolean
  gamepad: boolean
  /** The iPhone asked for the position in this connection. */
  listening: boolean
  /** The sentences it asked for: GGA, RMC, PASCD; null before it asked. */
  sentences: string[] | null
  /** Position updates sent in this connection. */
  sent: number
  /** The output: method, saved switch, availability, operation (gpsApi.ts); absent from an app before USB GPS. */
  output?: GpsOutput
  usbSetup?: UsbSetupView
  /** The recording track playback has loaded (gps/trackApi.ts); null or absent while none is. */
  track?: TrackState | null
}

/** A window is available while its feature is on; only then can it be shown or hidden. */
export interface WindowState {
  available: boolean
  visible: boolean
}

export interface AppState extends SupportState, PlatformState {
  bufferedAudio: {
    state: 'loading' | 'playing' | 'paused' | 'empty'; seconds: number; bytes: number
    multichannelOutput?: 'surround' | 'downmix'
    spatial?: true
  } | null
  version: number
  /** Moves on with each settings save; the page re-reads /api/settings when it changes, since the state omits them. */
  settingsVersion: number
  phase: Phase; screen: Screen
  error: { message: string; at: string } | null
  knownIphone: boolean
  canShowCarPlay: boolean
  autoshow: boolean
  /** The app connects on its own (ui.autoconnect, or a session lost from CarPlay): the page waits, black, until it fails. */
  waiting: boolean
  /** The HUD's demos on the AltScreen (Experiments): the one playing, and whether one can (the AltScreen is on). */
  demo: { playing: DemoKind | null; available: boolean } | null
  /** The GPS car (the GPS page); null without one. */
  gps: GpsState | null
  /** This page is in ChairPlay's window (WebView2) rather than a browser; a tab never is (App.tsx). */
  embedded: boolean
  /**
   * The port the page is served on, and ui.port's, which another program had at start when the two differ; whether
   * this run listens on the network (ui.network at start), and then the addresses another device opens it at.
   */
  uiServer: { port: number; configuredPort: number; network: boolean; urls: string[] }
  wifi: { ssid: string; security: string; passphraseSet: boolean }
  reconnectPending: string[]
  restartPending: string[]
  windows: Record<WindowName, WindowState>
  /**
   * The main window's client area, the picture's size, and the smallest the window gets (Windows' display scale grows
   * it), in screen pixels; null without a main window.
   */
  mainWindow: WindowSizes | null
  /** The AltScreen's window, the same way; null without an AltScreen. */
  altscreenWindow: WindowSizes | null
  /** The virtual car's two wells in the AltScreen's frame (left first), empty while the AltScreen is off. */
  altscreenWells: { x: number; y: number; radius: number }[]
  /** Null when the app has no controls window. */
  controls: ControlsState | null
  /** The controls window shows each button's key always, not only while Alt is held (ui.controls.keys). */
  controlsKeys: boolean
  /** Get started is done: an iPhone has connected since the last Forget this iPhone. */
  setupDone: boolean
  /** ui.accent, #rrggbb: the colour every accent shade of the pages is made from. */
  accent: string
  /** ui.tint: the palette of greys the settings take (styles/tints.css); black for any value it has none for. */
  tint: string
  /** The controls window's palette: ui.tint when ui.tint.controls (a hand edit) is true, black otherwise. */
  controlsTint: string
  /** ui.skin: fluent (Windows 11's Fluent), or classic; fluent for any other value. */
  skin: string
  /** ui.theme, Fluent's: system (Windows' app mode), light, or dark; system for any other value. */
  theme: string
  /** The release the last update check found (updates.latest), while it is newer than this build; null otherwise. */
  updateAvailable: string | null
  /** Which build this is: this repository's commit and the DiPlay core's; null for one the build did not record. */
  about: {
    /** The release, X.Y.Z; null for a development build. */
    version: string | null
    app: BuildCommit | null
    core: BuildCommit | null
    /** What a report needs, for Copy details and New issue: the build, the core, and Windows. */
    details: string
  }
  setup: {
    mfiFolder: string
    mfiPresent: boolean
    firewall: Firewall
    firewallCommands: string
    /** The paired iPhone's name, as Windows lists it; null when none is paired. Read again every few seconds. */
    pairedIphone: string | null
    /** The Wi-Fi network this PC is on; null when it is on none. */
    pcWifi: string | null
    ethernet?: { id: string; label: string; addresses: string[] }[]
    ethernetSelected?: string | null
    networkError?: boolean
    /** The PC is on Wi-Fi, but Windows hides the network: location is off for desktop apps. */
    wifiHidden?: boolean
    settingsFile: string
    /**
     * The iPhone's notifications over Bluetooth LE: coming in, the iPhone out of reach, or none since it has no LE
     * pairing with this PC (one paired before ChairPlay paired it itself); missing until the app has tried.
     */
    notifications?: 'receiving' | 'out-of-reach' | 'unpaired'
    /** Pair's progress: the iPhone asking its user to confirm, or the last try failed; missing otherwise. */
    pairing?: 'asking' | 'failed'
    /** Forget was pressed and Pair has not paired since: the iPhone holds its old pairing until its user forgets this PC. */
    pairAgain?: boolean
    /** Messages over the Bluetooth pairing; forbidden by the iPhone's switch for this PC; missing while not connected. */ messages?: 'receiving' | 'forbidden' | null
  }
}

export interface SettingsData {
  /** Every setting the screens change, except the Wi-Fi password, which never leaves the app. */
  values: Record<string, string>
  passphraseSet: boolean
  applies: Record<string, Applies>
  display: { width: number; height: number }
  /**
   * The sound devices Java Sound lists, by name; empty when it fails. The defaults name the devices Windows default
   * stands for, as Windows names them; null when there is none, or Windows did not say.
   */
  audio: { outputs: string[]; inputs: string[]; defaultOutput?: string | null; defaultInput?: string | null }
}

export type { ActionKeys, ControlsData } from './inputApi'

export type SaveOutcome = { ok: true; applies: Record<string, Applies> } | { ok: false; errors: Record<string, string> }

/** Where Windows locates this PC (WindowsLocation.kt), or why it does not say. */
export type WindowsLocation = { latitude: number; longitude: number } | { error: 'denied' | 'unknown' }

/** The logs and screenshots folders' sizes in bytes, by folder. */
export type FolderSizes = Partial<Record<'logs' | 'screenshots' | 'developerTools', number>>

/** What the screens need from the app; tests pass a fake. */
export interface Backend extends GpsBackend, SupportBackend, InputBackend {
  settings(): Promise<SettingsData>
  save(changes: Record<string, string>): Promise<SaveOutcome>
  /** The saved Wi-Fi password, for the eye beside it; null when none is saved. Nothing else carries it. */
  savedPassphrase(): Promise<string | null>
  /** Plays a HUD demo on the AltScreen, or stops it (null); false when none can play. */
  demo(kind: DemoKind | null): Promise<boolean>
  /** Sets the app's volume to [level] percent, unmuting it. */
  volume(level: number): Promise<boolean>
  /** Where Windows locates this PC, or why it does not say: location off or not let ("denied"), or no fix. */
  windowsLocation(): Promise<WindowsLocation>
  /** Turns drive mode on or off, as F2 does; false while the GPS is off. */
  driveMode(on: boolean): Promise<boolean>
  /** Track playback's Open…, Play, Pause, or Stop; 'open' shows the Windows Open dialog, its outcome comes as state. */
  track(action: TrackAction): Promise<boolean>
  /** Null when connecting started, else why not. */
  connect(): Promise<string | null>
  reconnect(): Promise<void>
  /** Ends the session or the bring-up; the app then waits for Connect. */
  disconnect(): Promise<void>
  show(screen: Screen): Promise<boolean>
  /** Shows or hides a window; false when it is not available. Its new state comes with the next app state. */
  window(name: WindowName, visible: boolean): Promise<boolean>
  /** Presses ([down]) or releases a controls window button: a key of input.properties without "key.". */
  control(action: string, down: boolean): Promise<void>
  /**
   * Hands a key pressed on the page on to the app, as pressed on the window: its name as input.properties writes
   * it. [everything] over the controls window; over the settings the app takes only its own keys (F11, F12 and such).
   */
  key(name: string, phase: KeyPhase, everything: boolean): Promise<void>
  keyboardFocus(client: string, focused: boolean): Promise<void>
  /** Shows [content] on the AltScreen; false when it cannot be shown now. */
  altscreen(content: AltscreenContent): Promise<boolean>
  /** Opens a Windows page or folder, or a web page tagged with where in the app [from]; false when it did not open. */
  open(place: WindowsPlace, from?: string): Promise<boolean>
  /** Checks for an update and keeps the request pending until its Windows dialog is dismissed. */
  checkUpdates(): Promise<boolean>
  /** The logs and screenshots folders' sizes in bytes; 0 for an empty or missing one. */
  folderSizes(): Promise<FolderSizes>
  /** Resizes [window] to one screen pixel per picture pixel; false when there is no such window. */
  actualSize(window: PictureWindow): Promise<boolean>
  /** Adds the firewall rule with the consent Windows asks for; false when it was not given or the rule failed. */
  addFirewallRule(): Promise<boolean>
  /** Asks the app to read the setup again: Bluetooth, the network, the firewall, and the MFi files. */
  checkSetup(): Promise<void>
  /** Forget this iPhone: the session ends, its pairing on this PC and ChairPlay's records go, and Get started opens. */
  forget(): Promise<boolean>
  /** Pairs the iPhone over Bluetooth LE, which makes its classic pairing too; its progress comes as setup.pairing. */
  pairIphone(): Promise<boolean>
  /** Draws the AltScreen's safe area for a moment, or [view]'s, inside its part of the frame. */
  showAltscreenFrame(view?: string): Promise<boolean>
  /**
   * Opens the settings in the PC's default browser, at their address on this PC or at [url], one of uiServer.urls;
   * false when none opened.
   */
  openInBrowser(url?: string): Promise<boolean>
}
