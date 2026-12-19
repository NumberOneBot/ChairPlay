import { useEffect } from 'react'
import type { Backend } from '../api'

/**
 * Asks the app to re-check the setup when the page opens and whenever the window regains focus.
 *
 * Focus comes back as the user returns from Windows Settings or File Explorer.
 * The app checks Bluetooth, the network, the firewall, and the MFi files only when asked; results come with the next state.
 */
export function useSetupChecks(backend: Backend) {
  useEffect(() => {
    const check = () => {
      backend.checkSetup().catch(() => {})
    }
    check()
    window.addEventListener('focus', check)
    return () => window.removeEventListener('focus', check)
  }, [backend])
}
