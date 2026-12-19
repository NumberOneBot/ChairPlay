import type { ReactNode } from 'react'
import type { AppState, Backend, WindowName } from '../api'
import { keyLabel } from '../ControlsScreen'
import type { Steps } from '../setup/steps'
import { describe, type Status } from '../status'
import { AltScreenColorIcon, CarPlayColorIcon, ControlsColorIcon } from './colorIcons'
import { AltScreenIcon, CarPlayIcon, ControlsIcon, DisconnectIcon, ReconnectIcon } from './icons'
import { PendingMark } from './PendingMark'
import { SECTIONS, sectionsOf } from './sections'
import { networkWaits } from '../pages/NetworkConnection'

const DOT = { ok: 'ok', busy: 'busy', warn: 'warn', idle: '' } as const

/**
 * The bar over every page: window buttons at the left, connection status and actions at the right.
 *
 * The window buttons act on the app's own windows; a browser tab never shows CarPlay itself.
 * Connect becomes Reconnect and Disconnect once connecting begins, so a stuck attempt can be ended.
 * Reconnect is ringed while changes wait for the next connection.
 * In a narrow window the window buttons drop their labels, and the status gives way before the buttons.
 */
export function Toolbar({ state, backend, guide }: { state: AppState; backend: Backend; guide?: Steps | null }) {
  const session = state.canShowCarPlay
  // Fluent draws the window icons in color, Classic in the text color.
  const color = state.skin !== 'classic'
  const titles = (keys: string[]) => sectionsOf(keys).map((id) => SECTIONS.find((section) => section.id === id)!.title)
  const restart = titles(state.restartPending)
  const reconnect = titles(state.reconnectPending)
  const idle = state.phase === 'setup' || state.phase === 'idle'
  const reconnectKey = state.controls?.keys.reconnect
  const keyHint = reconnectKey ? ` (${keyLabel(reconnectKey)})` : ''
  const status = statusOf(state, guide, idle)
  const connectWaits = connectBlockedBy(state, guide)
  return (
    <header className="tb">
      <button
        type="button"
        className="btn"
        aria-label="CarPlay"
        data-testid="tb-carplay"
        disabled={!session}
        title={carPlayButtonTip(session, state.embedded)}
        onClick={() => backend.show('carplay')}
      >
        {color ? <CarPlayColorIcon /> : <CarPlayIcon />}
        <span className="label">CarPlay</span>
      </button>
      <WindowButton state={state} backend={backend} name="altscreen" label="AltScreen" icon={color ? <AltScreenColorIcon /> : <AltScreenIcon />} />
      <WindowButton state={state} backend={backend} name="controls" label="Controls" icon={color ? <ControlsColorIcon /> : <ControlsIcon />} />
      <span className="grow" />
      {/* The sign alone, without its text: at 640 px the text and the status don't both fit */}
      {restart.length > 0 && (
        <PendingMark
          what="restart"
          className="pending"
          label="Restart needed"
          title={`Restart ChairPlay to apply: ${restart.join(', ')}`}
        />
      )}
      {restart.length > 0 && <span className="sep" />}
      <span className="chip" title={status.detail}>
        <span className={`dot ${DOT[status.tone]}`} />
        <b>{status.title}</b>
      </span>
      <span className="sep" />
      {idle ? (
        <button
          type="button"
          className="btn primary"
          data-testid="tb-connect"
          disabled={connectWaits !== null}
          title={connectWaits ?? 'Connect to the iPhone'}
          onClick={() => backend.connect()}
        >
          Connect
        </button>
      ) : (
        <>
          <button
            type="button"
            className="btn icon reconnect"
            aria-label="Reconnect"
            data-testid="tb-reconnect"
            data-pending={reconnect.length > 0 || undefined}
            title={
              (reconnect.length > 0
                ? `Reconnect to apply: ${reconnect.join(', ')}`
                : 'Reconnect: end the session and connect again') + keyHint
            }
            onClick={() => backend.reconnect()}
          >
            <ReconnectIcon />
          </button>
          <button
            type="button"
            className="btn icon"
            aria-label="Disconnect"
            data-testid="tb-disconnect"
            title="Disconnect: end the CarPlay session; connect again with Connect"
            onClick={() => backend.disconnect()}
          >
            <DisconnectIcon />
          </button>
        </>
      )}
    </header>
  )
}

/** The CarPlay button's tooltip; Esc shows CarPlay only from inside the app's window ([embedded]). */
function carPlayButtonTip(session: boolean, embedded: boolean): string {
  if (!session) return 'Connect the iPhone first'
  if (embedded) return 'Show CarPlay (Esc)'
  return "Show CarPlay in ChairPlay's window"
}

/** Under Get started ([guide]), while not connecting, the status says where the steps stand; else the connection's. */
function statusOf(state: AppState, guide: Steps | null | undefined, idle: boolean): Status {
  if (!guide || !idle) return describe(state)
  if (guide.allDone) return { title: 'Not connected', detail: 'Every step is done.', tone: 'idle' }
  return { title: 'Not set up', detail: 'Finish the steps below.', tone: 'warn' }
}

/** Why Connect is off, or null when it can start; under Get started it waits for the last step. */
function connectBlockedBy(state: AppState, guide: Steps | null | undefined): string | null {
  const network = networkWaits(state)
  if (network !== null) return network
  if (guide) return guide.connectWaits
  if (state.phase === 'setup') return 'Enter the iPhone Wi-Fi network first'
  return null
}

/**
 * Shows or hides one of the app's other windows; lit while the window shows.
 *
 * Disabled without a session or while the window's feature is off.
 * It lights from the app's state, not on the click, so it shows what is really on screen.
 */
function WindowButton(props: { state: AppState; backend: Backend; name: WindowName; label: string; icon: ReactNode }) {
  const { available, visible } = props.state.windows[props.name]
  const session = props.state.canShowCarPlay
  const shown = session && available && visible
  const title = windowButtonTip(props.name, props.label, session, available)
  return (
    <button
      type="button"
      className={`btn ${shown ? 'on' : ''}`}
      aria-label={props.label}
      data-testid={`tb-${props.name}`}
      aria-pressed={shown}
      disabled={!session || !available}
      title={title}
      onClick={() => props.backend.window(props.name, !visible)}
    >
      {props.icon}
      <span className="label">{props.label}</span>
    </button>
  )
}

/** A window button's tooltip: what turns it on while it is off, else what it does. */
function windowButtonTip(name: WindowName, label: string, session: boolean, available: boolean): string {
  if (!session) return 'Connect the iPhone first'
  if (!available) return `Turn on the ${label} on its page first`
  return `Show or hide the ${name === 'controls' ? 'controls' : label} window`
}
