import type { AppState, Backend } from '../api'
import type { Settings } from '../shell/useSettings'
import { About, AboutHead, Version } from './About'

/**
 * The About page: the app's head, its build and update checks, the credits, and help.
 *
 * It never waits for the settings; the update switch stays off until they are in.
 */
export function AboutPage({
  state,
  backend,
  settings,
  onShowGuide,
}: {
  state: AppState
  backend: Backend
  settings: Settings
  onShowGuide: () => void
}) {
  return (
    <>
      <AboutHead />
      <Version state={state} backend={backend} settings={settings} />
      <About state={state} backend={backend} onShowGuide={onShowGuide} />
    </>
  )
}
