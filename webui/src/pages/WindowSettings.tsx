import type { AppState } from '../api'
import { supports } from '../i18n/platform'
import { Group, Message, Row, Switch } from '../shell/controls'
import type { Settings } from '../shell/useSettings'

/**
 * The Application page's Windows group, each window's own switches, a row each under the window's name; then Calls and
 * notifications, what the iPhone's calls and notifications do on the PC. All apply at once and change nothing of the
 * iPhone's session.
 */
export function WindowSettings({ settings, notifications, messages }: {
  settings: Settings
  notifications?: AppState['setup']['notifications']
  messages?: AppState['setup']['messages']
}) {
  const toggle = (key: string, label: string, testId: string, disabled = false, on = settings.value(key) === 'true') => (
    <>
      <Switch
        label={label}
        checked={on}
        onChange={(checked) => settings.save({ [key]: String(checked) })}
        testId={testId}
        disabled={disabled}
      />
      {settings.error(key) && <span className="errtext">{settings.error(key)}</span>}
    </>
  )
  // The notifications come over Bluetooth LE, the messages alone over the plain pairing (owner, 2026-12-07). Where the
  // system has neither, the switches show, held, under the notice (owner, 2026-12-06).
  const le = supports('iphoneNotifications')
  const noLe = le || supports('iphoneMessages') ? null : 'Needs a Bluetooth LE connection to the iPhone'
  // The iPhone's notifications come over Bluetooth LE, on unless turned off (owner, 2026-12-05).
  const shown = settings.value('window.iphone.notifications') !== 'false'
  const frontWaits = noLe ?? (!shown
    ? 'Turn on Show iPhone notifications first'
    : notifications === 'unpaired' ? 'Pair the iPhone again on the Connection page first' : null)
  return (
    <>
      <Group title="Windows" />
      {/* The AltScreen's switch first (owner, 2026-11-12) */}
      <Row label="AltScreen">{toggle('altscreen.always.on.top', 'Always on top', 'app-altscreen-on-top')}</Row>
      <Row label="Controls">{toggle('controls.always.on.top', 'Always on top', 'app-controls-on-top')}</Row>
      <Row label="CarPlay">{toggle('window.always.on.top', 'Always on top', 'app-carplay-on-top')}</Row>
      <Row title="Keep ChairPlay's icon in the system tray. Minimizing the CarPlay window takes it there, off the taskbar, with the other windows. Click the icon to show or hide them.">
        {toggle('window.tray', 'Minimize to the system tray', 'app-tray')}
      </Row>
      {/* Under the tray's switch (owner, 2026-12-06) */}
      <Row title="Show the iPhone's battery in the CarPlay window's title while CarPlay runs, with a bolt while it charges">
        {toggle('window.title.battery', 'Show iPhone battery in the title', 'app-carplay-title-battery')}
      </Row>
      {/* What the iPhone's calls and notifications do on the PC, a group of their own (owner, 2026-12-05) */}
      <Group title="Calls and notifications" />
      {/* Why the notification switches are held (owner, 2026-12-06); Pair again only where ChairPlay can pair */}
      {(noLe || notifications === 'unpaired') && (
        <Message tone="info" head="iPhone notifications need a Bluetooth LE connection."
          text={noLe ? null : 'Pair the iPhone again on the Connection page.'} testId="notifications-need-le" />
      )}
      {/* The iPhone's own switch for this PC, off until its user turns it on (owner's iPhone, 2026-12-06) */}
      {messages === 'forbidden' && (
        <Message tone="info" head="iPhone messages are off for this PC."
          text="On the iPhone, allow message notifications in Settings › Bluetooth › (i) next to this PC." testId="messages-forbidden" />
      )}
      <Row title={noLe ?? (le
        ? "Show the iPhone's notifications as Windows notifications. One delivered quietly on the iPhone goes to the notification center without popping up."
        : "Show the iPhone's messages as Windows notifications. Other apps' notifications need a Bluetooth LE connection.")}>
        {toggle('window.iphone.notifications', 'Show iPhone notifications', 'app-iphone-notifications', noLe !== null, shown)}
      </Row>
      <Row className="hint-row">
        <span className="hint">Calls and iPhone notifications also stay in the Windows notification center</span>
      </Row>
      {/* Off unless turned on, above Bring to front (owner, 2026-12-06): a flash on each notification grew tiresome */}
      <Row label="Flash taskbar"
        title={frontWaits ?? "Flash the CarPlay window's taskbar button for a few seconds when a notification comes in on the iPhone"}>
        {toggle('window.flash.on.notification', 'On a notification', 'app-carplay-flash-on-notification', frontWaits !== null)}
      </Row>
      {/* Bring to front as the rows' label, as a window's name is in Windows (owner, 2026-12-05) */}
      <Row label="Bring to front"
        title={frontWaits ?? 'Bring the CarPlay window to the front when a notification comes in on the iPhone'}>
        {toggle('window.front.on.notification', 'On a notification', 'app-carplay-front-on-notification', frontWaits !== null)}
      </Row>
      <Row title="Show the CarPlay window and bring it to the front when a call comes in. Its taskbar button flashes on a call either way.">
        {toggle('window.front.on.call', 'On a call', 'app-carplay-front-on-call')}
      </Row>
    </>
  )
}
