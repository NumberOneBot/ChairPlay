import type { AppState, Backend } from '../api'
import type { Settings } from '../shell/useSettings'
import { AppearanceSettings } from './AppearanceSettings'
import { BrowserAccess } from './BrowserAccess'
import { ExperimentsPage } from './ExperimentsPage'
import { WindowSettings } from './WindowSettings'

/**
 * The app's own settings: its windows, its look, the settings browser, then what was the Experiments page, its logs,
 * integrations and HUD demo (owner, 2026-11-11). Which build this is and help are on About.
 */
export function ApplicationPage({ state, backend, settings }: { state: AppState; backend: Backend; settings: Settings }) {
  return (
    <>
      <WindowSettings settings={settings} notifications={state.setup.notifications} messages={state.setup.messages} />
      <AppearanceSettings state={state} settings={settings} />
      <BrowserAccess state={state} backend={backend} settings={settings} />
      <ExperimentsPage state={state} backend={backend} settings={settings} />
    </>
  )
}
