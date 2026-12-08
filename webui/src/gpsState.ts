// The GPS car as the app reports it (state.gps), for the GPS page.
import type { TrackState } from './gps/trackApi'
import type { GpsOutput, UsbSetupView } from './gpsApi'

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
