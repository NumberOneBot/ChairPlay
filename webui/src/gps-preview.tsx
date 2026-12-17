// Development-only entry point: the GPS page, the USB setup and Experiments on the fixtures (gpsFixtures.ts), with no
// app behind them. ?s=<scene>&section=<GPS|Experiments> picks what shows; scenes is the list of them, for the check.
import { useEffect, useMemo, useState } from 'react'
import { createRoot } from 'react-dom/client'
import type { AppState } from './api'
import { FakeBackend } from './fakeBackend'
import type { TrackState } from './gps/trackApi'
import type { GpsOutput, UsbSetupView } from './gpsApi'
import { outputs, setups, tracks } from './gpsFixtures'
import { appScenes } from './preview/appScenes'
import { ControlsScreen } from './ControlsScreen'
import { applySkin, applyTint, tintFor } from './accent'
import { gpsState } from './gps/gpsTesting'
import { Shell } from './shell/Shell'
import { appState } from './testing'
import './styles/index.css'

export interface Scene {
  output: GpsOutput
  setup?: UsbSetupView
  section?: string
  /** The Developer tools folder's size, for Experiments. */
  tools?: number
  connected?: boolean
  /** Settings that wait for the next connection (the state's reconnectPending). */
  pending?: string[]
  /** The recording track playback has loaded. */
  track?: TrackState
  /** Input page: actions' inputs other than the defaults, and the joysticks plugged in. */
  inputs?: Record<string, string[]>
  devices?: Record<string, string>
  /** Input page: the profiles, the one shown, and whether another app holds it. */
  profile?: { profiles: string[]; profile: string; held?: boolean }
  /** The app's state past the GPS output: Get started, Connection's errors, the waiting screen. */
  state?: Partial<AppState>
  /** Saved settings other than the fixtures'. */
  values?: Record<string, string>
  /** The controls window's page instead of the settings. */
  controls?: boolean
}

/** [state] with [track] loaded in its GPS. */
const tracked = (state: AppState, track?: TrackState): AppState =>
  track ? { ...state, gps: { ...state.gps!, track } } : state

const prepared = outputs.usbUnprepared
const starting: GpsOutput = {
  ...outputs.stoppingUsb,
  operation: { ...outputs.stoppingUsb.operation!, kind: 'enable' },
}

/** The states the mock draws, and the few the owner added (reconnect needed, no position, Apple Devices closed, locked). */
export const SCENES: Record<string, Scene> = {
  carplay: { output: outputs.carplayOn },
  'usb-unprepared': { output: outputs.usbUnprepared },
  'usb-no-cable': { output: outputs.usbPreparedNoCable },
  'usb-on': { output: outputs.usbOn },
  'usb-no-position': { output: outputs.usbNoPosition },
  'reconnect-needed': { output: outputs.reconnectNeeded, pending: ['gps.method'] },
  connect: { output: prepared, setup: setups.connect },
  drivers: { output: prepared, setup: setups.drivers },
  'apple-closed': { output: prepared, setup: setups.appleDevicesClosed },
  locked: { output: prepared, setup: setups.locked },
  trust: { output: prepared, setup: setups.trust },
  'dev-hidden': { output: prepared, setup: setups.developerHidden },
  'dev-revealed': { output: prepared, setup: setups.developerRevealed },
  'dev-lost': { output: prepared, setup: setups.developerLinkLost },
  'tools-missing': { output: prepared, setup: setups.toolsMissing },
  downloading: { output: prepared, setup: setups.downloading },
  'download-error': { output: prepared, setup: setups.downloadError },
  cached: { output: prepared, setup: setups.cached },
  connecting: { output: prepared, setup: setups.connecting },
  ready: { output: prepared, setup: setups.ready },
  'ready-enable': { output: prepared, setup: setups.readyEnable },
  starting: { output: starting },
  stopping: { output: outputs.stoppingUsb },
  'startup-missing': { output: outputs.usbStartupMissing, connected: false },
  'startup-missing-carplay': { output: outputs.usbStartupMissing, connected: true },
  'track-empty': { output: outputs.usbOn },
  'track-stopped': { output: outputs.usbOn, track: tracks.stopped },
  'track-playing': { output: outputs.usbOn, track: tracks.playing },
  'track-off': { output: outputs.usbOff, track: tracks.stopped },
  'track-unreadable': { output: outputs.usbTrackUnreadable, track: tracks.stopped },
  'input-custom': {
    output: outputs.carplayOff,
    section: 'Input',
    inputs: {
      'key.car.screen': ['Joy 030000006d04000072c2000000000000 Button 5'],
      'key.knob.left': ['Left', 'Pad Left', 'Pad LeftX-'],
    },
    devices: { '030000006d04000072c2000000000000': 'Logitech G29 Driving Force Racing Wheel' },
  },
  // A profile of one's own for the wheel, and the same held by another app through its telemetry (the site's guide).
  'input-profile': {
    output: outputs.carplayOff,
    section: 'Input',
    inputs: { 'key.car.screen': ['Joy 030000006d04000072c2000000000000 Button 5'] },
    devices: { '030000006d04000072c2000000000000': 'Logitech G29 Driving Force Racing Wheel' },
    profile: { profiles: ['Default', 'Desk', 'Wheel'], profile: 'Wheel' },
  },
  'input-held': {
    output: outputs.carplayOff,
    section: 'Input',
    inputs: { 'key.car.screen': ['Joy 030000006d04000072c2000000000000 Button 5'] },
    devices: { '030000006d04000072c2000000000000': 'Logitech G29 Driving Force Racing Wheel' },
    profile: { profiles: ['Default', 'Desk', 'Wheel'], profile: 'Wheel', held: true },
    // The app turns Global controllers on while another app holds a profile (GlobalShortcuts.tsx reads its state).
    state: { controls: { ...appState().controls!, globalJoysticks: true } },
  },
  // The held profile kept to fewer keys: a lock after its name (owner, 2026-12-17).
  'input-locked': {
    output: outputs.carplayOff,
    section: 'Input',
    profile: { profiles: ['Default', 'Desk', 'Wheel'], profile: 'Wheel', held: true },
    state: { controls: { ...appState().controls!, globalJoysticks: true, profileHeld: true, profileLocked: true } },
  },
  // A cockpit cursor's profile: its notice under the profile's buttons (owner, 2026-12-12).
  'input-cursor': { output: outputs.carplayOff, section: 'Input', inputs: { 'key.cursor': ['Pad RB'] } },
  'experiments-empty': { output: outputs.carplayOff, section: 'Experiments' },
  'experiments-cached': { output: outputs.carplayOff, section: 'Experiments', tools: 16_680_000 },
  ...appScenes,
}

function Preview() {
  const query = new URLSearchParams(location.search)
  const name = query.get('s') ?? 'carplay'
  const scene = SCENES[name] ?? SCENES.carplay
  const section = query.get('section') ?? scene.section ?? 'GPS'
  // ?update=1.1.1: the release the last update check found, offered on About
  const update = query.get('update')
  // ?skin=fluent&theme=light&tint=black: the look; the app's defaults (Tint.kt) without them
  const look = { skin: query.get('skin') ?? 'classic', theme: query.get('theme') ?? 'system', tint: query.get('tint') ?? 'slate' }
  const real = useMemo(
    () => tracked(gpsState(scene.output, scene.setup, { ...look, reconnectPending: scene.pending ?? [], updateAvailable: update, ...(scene.connected === false ? { phase: 'idle' as const, canShowCarPlay: false } : {}), ...scene.state }), scene.track),
    [scene, update],
  )
  // The page opens its section while the window is free; the scene's own state, locked or not, comes after.
  const free = useMemo(() => tracked(gpsState({ ...scene.output, operation: null }, scene.setup, { ...look, ...scene.state, phase: real.phase, canShowCarPlay: real.canShowCarPlay, reconnectPending: real.reconnectPending }), scene.track), [scene, real])
  // The look the app gives the page (App.tsx): ui.skin, and the tint of its settings or of the controls window.
  useEffect(() => applySkin(real.skin), [real.skin])
  useEffect(() => applyTint(tintFor(real, scene.controls === true, true)), [real, scene])
  const [state, setState] = useState(free)
  const backend = useMemo(() => {
    const fake = new FakeBackend()
    fake.data = { ...fake.data, values: { ...fake.data.values, 'gps.start': '50.45010, 30.52340', 'gps.heading': '90' } }
    if (scene.tools !== undefined) fake.sizes = { logs: 2_516_582, screenshots: 19_503_000, developerTools: scene.tools }
    else fake.sizes = { logs: 2_516_582, screenshots: 19_503_000 }
    for (const [key, keys] of Object.entries(scene.inputs ?? {})) fake.bindings!.actions[key].keys = keys
    if (scene.devices) fake.bindings!.devices = scene.devices
    if (scene.profile) Object.assign(fake.bindings!, scene.profile)
    if (scene.values) fake.data = { ...fake.data, values: { ...fake.data.values, ...scene.values } }
    return fake
  }, [scene])
  useEffect(() => {
    const timer = setInterval(() => {
      const tab = document.querySelector<HTMLButtonElement>(`[role=tab][aria-label="${section}"]`)
      if (!tab) return
      tab.click()
      clearInterval(timer)
      setTimeout(() => setState(real), 150)
    }, 50)
    return () => clearInterval(timer)
  }, [real, section])
  if (scene.controls) return <ControlsScreen state={real} backend={backend} />
  return <Shell state={state} backend={backend} />
}
createRoot(document.getElementById('root')!).render(<Preview />)
