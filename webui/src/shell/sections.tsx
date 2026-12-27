import type { ReactNode } from 'react'
import {
  AboutIcon,
  AltScreenLineIcon,
  AudioIcon,
  CarPlayLineIcon,
  GpsIcon,
  KeyboardIcon,
  WifiIcon,
  WindowsIcon,
} from './icons'

/** The settings' pages, in the section list's order; the first opens. */
export const SECTIONS = [
  { id: 'connection', title: 'Connection', icon: <WifiIcon /> },
  { id: 'carplay', title: 'CarPlay', icon: <CarPlayLineIcon /> },
  { id: 'altscreen', title: 'AltScreen', icon: <AltScreenLineIcon /> },
  { id: 'audio', title: 'Audio', icon: <AudioIcon /> },
  { id: 'keyboard', title: 'Input', icon: <KeyboardIcon /> },
  { id: 'gps', title: 'GPS', icon: <GpsIcon /> },
  { id: 'application', title: 'Application', icon: <WindowsIcon /> },
  { id: 'about', title: 'About', icon: <AboutIcon /> },
] as const satisfies readonly { id: string; title: string; icon: ReactNode }[]

export type Section = (typeof SECTIONS)[number]['id']

/** The app's own settings, whatever their key starts with: its windows, its look, the settings browser, its logs. */
const APPLICATION_KEYS = new Set([
  'ui.tint',
  'ui.port',
  'ui.network',
  'window.keep.aspect',
  'window.always.on.top',
  'window.title.signal',
  'window.title.battery',
  'window.iphone.notifications',
  'window.front.on.call',
  'window.flash.on.notification',
  'window.front.on.notification',
  'window.tray',
  'window.tray.on.close',
  'altscreen.always.on.top',
  'controls.always.on.top',
])

/** The page a setting of settings.properties or input.properties is on. */
export function sectionOf(key: string): Section {
  if (key === 'updates.check.on.start') return 'about'
  if (APPLICATION_KEYS.has(key) || key.startsWith('log.')) return 'application'
  if (key.startsWith('display.') || key.startsWith('window.') || key.startsWith('video.')) return 'carplay'
  if (key.startsWith('altscreen.')) return 'altscreen'
  if (key.startsWith('audio.')) return 'audio'
  if (key.startsWith('gps.')) return 'gps'
  if (key.startsWith('key.') || key.startsWith('keyboard.')) return 'keyboard'
  return 'connection'
}

/** The pages with a setting in [keys], in the section list's order. */
export function sectionsOf(keys: readonly string[]): Section[] {
  const sections = new Set(keys.map(sectionOf))
  return SECTIONS.map(({ id }) => id).filter((id) => sections.has(id))
}
