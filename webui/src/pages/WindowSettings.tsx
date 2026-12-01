import { Group, Row, Switch } from '../shell/controls'
import type { Settings } from '../shell/useSettings'

/**
 * The Application page's Windows group: each window's own switches, a row each under the window's name. They apply at
 * once to the desktop window and change nothing of the iPhone's session.
 */
export function WindowSettings({ settings }: { settings: Settings }) {
  const toggle = (key: string, label: string, testId: string) => (
    <>
      <Switch
        label={label}
        checked={settings.value(key) === 'true'}
        onChange={(checked) => settings.save({ [key]: String(checked) })}
        testId={testId}
      />
      {settings.error(key) && <span className="errtext">{settings.error(key)}</span>}
    </>
  )
  return (
    <>
      <Group title="Windows" />
      {/* The AltScreen's switch first (owner, 2026-11-12) */}
      <Row label="AltScreen">{toggle('altscreen.always.on.top', 'Always on top', 'app-altscreen-on-top')}</Row>
      <Row label="CarPlay">{toggle('window.always.on.top', 'Always on top', 'app-carplay-on-top')}</Row>
      <Row title="Show the CarPlay window and bring it to the front when a call comes in. Its taskbar button flashes on a call either way.">
        {toggle('window.front.on.call', 'Bring to front on a call', 'app-carplay-front-on-call')}
      </Row>
      <Row title="Bring the CarPlay window to the front when the iPhone lowers the music to speak: a navigation prompt or Siri. Its taskbar button flashes while it speaks either way.">
        {toggle('window.front.on.duck', 'Bring to front on a voice prompt', 'app-carplay-front-on-duck')}
      </Row>
      <Row className="hint-row">
        <span className="hint">
          A voice prompt is the iPhone ducking the music to speak over it: a navigation prompt or Siri. The ducking is set in Audio &gt; Navigation prompts
        </span>
      </Row>
      <Row title="Bring the CarPlay window to the front when the iPhone plays a notification's sound. Its taskbar button flashes while the sound plays either way.">
        {toggle('window.front.on.notification', 'Bring to front on a notification', 'app-carplay-front-on-notification')}
        {/* Told by the sound's shape alone, which the iPhone may change (owner, 2026-12-01) */}
        <span className="exp">Experimental</span>
      </Row>
      <Row className="hint-row">
        <span className="hint">
          Notifications are told indirectly, by their sound. For it, in CarPlay, open Settings &gt; Announce Messages, turn on Announce Messages, and select Turn on Announcements
        </span>
      </Row>
      <Row title="Keep ChairPlay's icon in the system tray. Minimizing the CarPlay window takes it there, off the taskbar, with the other windows. Click the icon to show or hide them.">
        {toggle('window.tray', 'Minimize to the system tray', 'app-tray')}
      </Row>
    </>
  )
}
