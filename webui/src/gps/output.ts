import type { AppState } from '../api'
import type { GpsOutput } from '../gpsApi'
import type { Settings } from '../shell/useSettings'

/**
 * True when USB GPS is applied, set up, and its iPhone is on the cable.
 * Only then do the city presets and Track playback show; with simulation off they wait but stay visible.
 */
export function usbGpsReady(o: GpsOutput): boolean {
  return o.selected === 'usb' && o.applied === 'usb' && o.usbPrepared && o.device !== null && o.availability === 'ready'
}

/** The GPS output as the app reports it, or built from the settings when the state has none (not in yet, older app). */
export function outputOf(state: AppState, settings?: Settings): GpsOutput {
  const selected = settings?.value('gps.method') === 'usb' ? 'usb' : 'carplay'
  return (
    state.gps?.output ?? {
      selected,
      applied: selected,
      enabledIntent: settings?.value('gps.enabled') === 'true',
      activeMethod: null,
      running: false,
      availability: 'ready',
      reason: null,
      usbPrepared: false,
      device: null,
      successfulSends: 0,
      rateHz: 4,
      generation: 0,
      operation: null,
      notices: [],
    }
  )
}
