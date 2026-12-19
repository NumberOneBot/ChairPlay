// The GPS notices' words: the app reports only codes (gpsApi.ts), and the page words them here.
import type { GpsNotice } from '../gpsApi'
import type { TrackFormatReason } from './trackApi'

export interface NoticeText {
  head: string
  text: string
}

/** Why Open…'s file cannot be played, by the code the app sends (track-unreadable's args.reason). */
const TRACK_REASON_TEXT: Record<TrackFormatReason, string> = {
  'not-gpx': "It isn't a readable GPX file.",
  'not-vbo': "It isn't a readable VBO file.",
  'no-track': 'It has no GPS track.',
  'no-times': 'Its GPS points have no times.',
  'too-short': 'Its GPS track is too short.',
}

export function noticeText(notice: GpsNotice): NoticeText {
  switch (notice.code) {
    case 'usb-unavailable':
      return { head: 'USB GPS unavailable', text: 'Connect your iPhone with a USB cable to resume simulation.' }
    case 'usb-driver-off':
      return { head: 'USB GPS unavailable', text: 'Open Apple Devices and connect your iPhone with a USB cable.' }
    case 'track-unreadable': {
      // A reason code newer than this page reads as an unreadable file.
      const reason = notice.args.reason
      const known = reason !== undefined && Object.prototype.hasOwnProperty.call(TRACK_REASON_TEXT, reason)
      return { head: "Can't play this file", text: TRACK_REASON_TEXT[known ? (reason as TrackFormatReason) : 'not-gpx'] }
    }
  }
}
