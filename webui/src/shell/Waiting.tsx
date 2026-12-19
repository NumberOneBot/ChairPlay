import icon from '@icons/chairplay-256.png'
import type { AppState, Backend } from '../api'
import { describe } from '../status'

/**
 * The main window while the app connects by itself: the app's icon and the connection status.
 *
 * The settings replace it when an attempt fails, or at once from the Settings button.
 */
export function Waiting({ state, backend }: { state: AppState; backend: Backend }) {
  const status = describe(state)
  return (
    <div className="shell waiting">
      <img src={icon} alt="" />
      <div role="status">
        <p className="title">{status.title}</p>
        <p className="detail">{status.detail}</p>
      </div>
      <button type="button" className="btn small" data-testid="waiting-settings" title="Open the settings" onClick={() => backend.show('settings')}>
        Settings
      </button>
    </div>
  )
}
