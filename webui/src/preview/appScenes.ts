// The preview's scenes past the GPS page (gps-preview.tsx): Get started, the waiting screen, Connection's messages, the
// other settings pages, and the controls window, in the states the mockup (desktop-docs/mockups) drew.
import type { AppState } from '../api'
import type { Scene } from '../gps-preview'
import { outputs } from '../gpsFixtures'
import { appState } from '../testing'

const controls = appState().controls!

const APP = 'C:\\Users\\dark\\Documents\\ChairPlayApp'
const IPHONE = 'Kate’s iPhone'
const COMMANDS = `netsh advfirewall firewall add rule name="ChairPlay CarPlay inbound" dir=in action=allow program="${APP}\\ChairPlay.exe" protocol=TCP localport=7000-7010,49152-65535`
const JOIN_ERROR = 'Bluetooth control ended (RFCOMM closed) before the iPhone joined over Wi-Fi'

type Setup = AppState['setup']
type Wifi = AppState['wifi']

/** The setup the app finds: everything in place on the PC's network, with [changes]. */
const setup = (changes: Partial<Setup> = {}): Setup => ({
  mfiFolder: `${APP}\\offline-mfi`, mfiPresent: true, firewall: 'present', firewallCommands: COMMANDS,
  pairedIphone: IPHONE, pcWifi: 'Home', settingsFile: `${APP}\\settings.properties`, ...changes,
})
const wifi = (ssid: string, passphraseSet: boolean): Wifi => ({ ssid, security: 'WPA_WPA2', passphraseSet })

const idle: Partial<AppState> = { phase: 'idle', canShowCarPlay: false, error: null }

/** Get started: shown until an iPhone has connected once. */
const start = (found: Partial<Setup>, network: Wifi, extra: Partial<AppState> = {}): Scene => ({
  output: outputs.carplayOff,
  state: { ...idle, setupDone: false, screen: 'start', setup: setup(found), wifi: network, ...extra },
})

/** A settings page, connected unless [state] says otherwise. */
const page = (section: string, state: Partial<AppState> = {}, values?: Record<string, string>): Scene => ({
  output: outputs.carplayOn, section, state, values,
})

/** The Connection page, not connected, with [found] and [extra]. */
const connection = (found: Partial<Setup>, extra: Partial<AppState> = {}): Scene =>
  page('Connection', { ...idle, setup: setup(found), wifi: wifi('Home', true), ...extra })

const at = (message: string) => ({ message, at: '14:05:40' })

export const appScenes: Record<string, Scene> = {
  'gs-mfi': start({ mfiPresent: false, firewall: 'missing', pairedIphone: null }, wifi('', false), { phase: 'setup' }),
  'gs-firewall': start({ firewall: 'missing', pairedIphone: null }, wifi('', false)),
  'gs-blocked': start({ firewall: 'blocked', pairedIphone: null }, wifi('', false)),
  'gs-pair': start({ pairedIphone: null }, wifi('', false)),
  'gs-no-firewall': start({ firewall: 'off', pairedIphone: null }, wifi('', false)),
  'gs-wifi': start({}, wifi('Home', false)),
  'gs-other-network': { ...start({}, wifi('Office', true)), values: { 'wifi.ssid': 'Office' } },
  'gs-failed': start({}, wifi('Home', true), { phase: 'retrying', error: at(JOIN_ERROR) }),
  'gs-done': start({}, wifi('Home', true)),
  waiting: { output: outputs.carplayOff, state: { phase: 'calling', canShowCarPlay: false, waiting: true, setup: setup() } },
  'conn-problems': connection({ mfiPresent: false, firewall: 'missing', pairedIphone: null }, { phase: 'setup', wifi: wifi('', false) }),
  'conn-unpaired': connection({ pairedIphone: null }),
  'conn-connected': page('Connection', { setup: setup(), wifi: wifi('Home', true), restartPending: ['device.name'] }, { 'device.name': 'Kate’s Golf' }),
  'conn-disconnected': connection({}),
  'conn-joining': connection({}, { phase: 'joining' }),
  'conn-failed': connection({ firewall: 'blocked' }, { phase: 'retrying', error: at('No paired iPhone answered over Bluetooth (RFCOMM connect failed)') }),
  'conn-join': connection({ firewall: 'unknown' }, { phase: 'retrying', error: at(JOIN_ERROR) }),
  // The PC on Ethernet, not Wi-Fi: PC connection shows only then
  'conn-ethernet': connection({
    pcWifi: null,
    ethernet: [
      { id: '11111111-1111-1111-1111-111111111111', label: 'Ethernet', addresses: ['192.168.1.42'] },
      { id: '22222222-2222-2222-2222-222222222222', label: 'USB Ethernet', addresses: ['10.0.0.15'] },
    ],
    ethernetSelected: '11111111-1111-1111-1111-111111111111',
  }),
  'page-carplay': page('CarPlay'),
  'page-altscreen': page('AltScreen', {}, { 'altscreen.enabled': 'true' }),
  'page-altscreen-off': page('AltScreen', { windows: { altscreen: { available: false, visible: false }, controls: { available: true, visible: true } } }),
  'page-input': page('Input'),
  'page-audio': page('Audio'),
  'page-application': page('Application'),
  'page-about': page('About'),
  'controls-window': { output: outputs.carplayOn, controls: true, state: { controls: { ...controls, playing: true, held: ['knob.right'] } } },
  'controls-siri': { output: outputs.carplayOn, controls: true, state: { controls: { ...controls, voiceListening: true } } },
  'controls-keys': { output: outputs.carplayOn, controls: true, state: { controls: { ...controls, altHeld: true } } },
  'controls-off': {
    output: outputs.carplayOn, controls: true,
    state: { controls: { ...controls, altscreen: null, playing: true, volume: { level: 60, muted: true } } },
  },
}
