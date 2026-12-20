import { useEffect, useMemo, useState, useSyncExternalStore } from 'react'
import { applyAccent, applySkin, applyTint, tintFor } from './accent'
import type { AppState } from './api'
import { Api, type Lost } from './apiClient'
import { ControlsScreen } from './ControlsScreen'
import { setPlatform } from './i18n/platform'
import { LogsIcon } from './shell/icons'
import { Shell } from './shell/Shell'

/** Follows Windows' app mode, which WebView2 passes on as prefers-color-scheme; dark if matchMedia is missing. */
function useSystemDark(): boolean {
  const query = useMemo(() => window.matchMedia?.('(prefers-color-scheme: dark)'), [])
  return useSyncExternalStore(
    (changed) => {
      query?.addEventListener('change', changed)
      return () => query?.removeEventListener('change', changed)
    },
    () => query?.matches ?? true,
  )
}

export function App() {
  const api = useMemo(() => new Api(), [])
  const [state, setState] = useState<AppState | null>(null)
  const [lost, setLost] = useState<Lost>(false)
  // ChairPlay's window opens the page at ?window (ChairPlayUi.kt); anything else is a browser tab.
  // A tab never acts as the embedded window and never shows the black waiting screen.
  const windowPage = useMemo(() => new URLSearchParams(window.location.search).has('window'), [])

  useEffect(
    () => api.subscribe((next) => setState(windowPage ? next : { ...next, embedded: false, waiting: false }), setLost),
    [api, windowPage],
  )
  useEffect(() => applyAccent(state?.accent), [state?.accent])
  // The controls window opens /controls; everything else is the main window's settings.
  const controlsPage = window.location.pathname === '/controls'
  const systemDark = useSystemDark()
  const tint = state ? tintFor(state, controlsPage, systemDark) : undefined
  useEffect(() => applyTint(tint), [tint])
  useEffect(() => applySkin(state?.skin), [state?.skin])
  // Set before the pages render, since they pick their texts and parts by the platform.
  if (state) setPlatform(state)
  if (controlsPage) {
    return state ? <ControlsScreen state={state} backend={api} /> : <div className="controls-screen" />
  }
  if (!state && lost === 'failing') {
    // In .shell, where the buttons' style lives.
    return (
      <div className="shell">
        <div className="app-message">
          <p>ChairPlay hit an error and can't show its settings. Send its newest log with your report:</p>
          <button type="button" className="btn small" data-testid="failed-logs" onClick={() => api.open('logs')}>
            <LogsIcon />
            Logs
          </button>
        </div>
      </div>
    )
  }
  if (!state) {
    return <p className="app-message">{lost ? 'The app is not answering.' : 'Loading…'}</p>
  }
  return (
    <>
      <Shell state={state} backend={api} />
      {lost && (
        <div className="lost" role="status">
          Lost contact with the app. Trying again…
        </div>
      )}
    </>
  )
}
