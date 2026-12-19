import { useEffect } from 'react'
import type { Backend } from '../api'

/**
 * A random id for this page.
 * A page opened at this PC's network address is no secure context, so it lacks crypto.randomUUID.
 */
function clientId(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  return Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('')
}

/** The app drops the lease 2 s after the last renewal, so a closed or crashed page cannot hold it. */
const RENEW_MS = 1000

/**
 * Turns global shortcuts off while a browser tab has the focus, so typing there is not also a CarPlay key.
 *
 * The page holds a short lease while focused and while [global] shortcuts are on.
 * The app's own window (?window) needs none: its keys never count as pressed in the background.
 */
export function useKeyboardFocus(backend: Backend, global: boolean) {
  useEffect(() => {
    if (!global || new URLSearchParams(window.location.search).has('window')) return
    const client = clientId()
    let timer: number | undefined
    const send = (focused: boolean) => { void backend.keyboardFocus(client, focused).catch(() => {}) }
    const report = () => {
      const focused = document.hasFocus() && document.visibilityState !== 'hidden'
      if (focused === (timer !== undefined)) return
      send(focused)
      if (focused) timer = window.setInterval(() => send(true), RENEW_MS)
      else { window.clearInterval(timer); timer = undefined }
    }
    report()
    window.addEventListener('focus', report)
    window.addEventListener('blur', report)
    document.addEventListener('visibilitychange', report)
    return () => {
      window.removeEventListener('focus', report)
      window.removeEventListener('blur', report)
      document.removeEventListener('visibilitychange', report)
      if (timer !== undefined) { window.clearInterval(timer); send(false) }
    }
  }, [backend, global])
}
