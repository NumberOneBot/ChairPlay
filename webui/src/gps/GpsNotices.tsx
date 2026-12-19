import { useEffect, useState } from 'react'
import type { Backend } from '../api'
import type { GpsNotice, GpsOutput } from '../gpsApi'
import { Message } from '../shell/controls'
import { PhoneIcon } from './icons'
import { noticeText } from './noticeText'

/** The notices not yet expired; re-renders when the next one's expiresAt passes on the page's clock. */
export function useLiveNotices(notices: GpsNotice[]): GpsNotice[] {
  const [, tick] = useState(0)
  const next = notices.reduce<number | null>(
    (soonest, { expiresAt }) =>
      expiresAt !== null && expiresAt > Date.now() && (soonest === null || expiresAt < soonest) ? expiresAt : soonest,
    null,
  )
  useEffect(() => {
    if (next === null) return
    const timer = setTimeout(() => tick((count) => count + 1), Math.max(0, next - Date.now()) + 1)
    return () => clearTimeout(timer)
  }, [next])
  return notices.filter(({ expiresAt }) => expiresAt === null || expiresAt > Date.now())
}

/** One notice as a block. A method waiting for reconnect gets the settings' ⟳ mark instead. */
export function NoticeBlock({ notice, backend }: { notice: GpsNotice; backend?: Backend }) {
  const { head, text } = noticeText(notice)
  return (
    <Message tone={notice.tone} head={head} text={text} testId={`gps-notice-${notice.code}`}>
      {/* Same button as in the setup: Apple Devices runs usbmux while it is open. */}
      {notice.code === 'usb-driver-off' && backend && (
        <div className="acts">
          <button
            type="button"
            className="btn small"
            title="Start Apple Devices"
            data-testid="gps-open-apple-devices"
            onClick={() => void backend.open('apple-devices-app')}
          >
            <PhoneIcon />
            Open Apple Devices
          </button>
        </div>
      )}
    </Message>
  )
}

/**
 * The GPS page's notices, above the GPS group and never on other pages.
 *
 * An operation under way shows none, since the waiting switch already says so.
 * A file that can't be played is reported in Track playback, near Open…, not here.
 */
export function GpsNotices({ output, backend }: { output: GpsOutput; backend: Backend }) {
  const notices = useLiveNotices(output.notices).filter(({ code }) => code !== 'track-unreadable')
  return (
    <>
      {notices.map((notice) => (
        <NoticeBlock key={notice.id} notice={notice} backend={backend} />
      ))}
    </>
  )
}
