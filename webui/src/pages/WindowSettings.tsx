import type { AppState } from '../api'
import { supports } from '../i18n/platform'
import { Group, Message, Row, Switch } from '../shell/controls'
import type { Settings } from '../shell/useSettings'

/**
 * The Application page's Windows group, a row of switches per window, then Calls and notifications.
 *
 * All apply at once and leave the iPhone's session alone.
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
  // The notifications come over Bluetooth LE, the messages alone over the plain pairing.
  // Where the system has neither, the switches show held under the notice.
  const le = supports('iphoneNotifications')
  const noLe = le || supports('iphoneMessages') ? null : 'Needs a Bluetooth LE connection to the iPhone'
  // The iPhone's notifications are on unless turned off.
  const shown = settings.value('window.iphone.notifications') !== 'false'
  const frontWaits = noLe ?? (!shown
    ? 'Turn on Show iPhone notifications first'
    : notifications === 'unpaired' ? 'Pair the iPhone again on the Connection page first' : null)
  const tray = settings.value('window.tray') === 'true'
  return (
    <>
      <Group title="Windows" />
      <Row label="AltScreen">{toggle('altscreen.always.on.top', 'Always on top', 'app-altscreen-on-top')}</Row>
      <Row label="Controls">{toggle('controls.always.on.top', 'Always on top', 'app-controls-on-top')}</Row>
      <Row label="CarPlay">{toggle('window.always.on.top', 'Always on top', 'app-carplay-on-top')}</Row>
      {/* On unless turned off. */}
      <Row title="Resize the CarPlay window only with the picture's shape. When off, each side resizes on its own, with black around the picture.">
        {toggle('window.keep.aspect', "Keep the picture's shape", 'app-carplay-keep-shape', false, settings.value('window.keep.aspect') !== 'false')}
      </Row>
      <Row title="Show the iPhone's cellular signal in the CarPlay window's title while CarPlay runs, in bars out of four">
        {toggle('window.title.signal', 'Show iPhone signal in the title', 'app-carplay-title-signal')}
      </Row>
      <Row title="Show the iPhone's battery in the CarPlay window's title while CarPlay runs, with a bolt while it charges">
        {toggle('window.title.battery', 'Show iPhone battery in the title', 'app-carplay-title-battery')}
      </Row>
      <Row title="Keep ChairPlay's icon in the system tray. Each window minimized goes there alone, off the taskbar. Click the icon to show or hide the windows.">
        {toggle('window.tray', 'Minimize to the system tray', 'app-tray')}
      </Row>
      <Row title={tray
        ? "Closing the CarPlay window takes all windows to the system tray, and CarPlay keeps running. To close ChairPlay, choose Exit in the icon's menu."
        : 'Turn on Minimize to the system tray first'}>
        {toggle('window.tray.on.close', 'Close to the system tray', 'app-tray-on-close', !tray)}
      </Row>
      {/* What the iPhone's calls and notifications do on the PC. */}
      <Group title="Calls and notifications" />
      {/* Why the notification switches are held; Pair again only where ChairPlay can pair. */}
      {(noLe || notifications === 'unpaired') && (
        <Message tone="info" head="iPhone notifications need a Bluetooth LE connection."
          text={noLe ? null : 'Pair the iPhone again on the Connection page.'} testId="notifications-need-le" />
      )}
      {/* The iPhone's own switch for this PC, off until its user turns it on. */}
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
      {/* Off unless turned on: a flash on every notification gets tiresome. */}
      <Row label="Flash taskbar"
        title={frontWaits ?? "Flash the CarPlay window's taskbar button for a few seconds when a notification comes in on the iPhone"}>
        {toggle('window.flash.on.notification', 'On a notification', 'app-carplay-flash-on-notification', frontWaits !== null)}
      </Row>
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
