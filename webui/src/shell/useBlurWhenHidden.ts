import { useEffect } from 'react'

/**
 * Takes the focus off what has it as the page is hidden (CarPlay shown over it). ChairPlay's window gives the page the
 * keyboard back where it was as it shows again, and shown by a key (F1) Chromium then ringed that button as if Tab had
 * reached it; with nothing focused there is nothing to ring. Tab still rings what it reaches.
 */
export function useBlurWhenHidden() {
  useEffect(() => {
    const hidden = () => {
      if (document.visibilityState === 'hidden' && document.activeElement instanceof HTMLElement) document.activeElement.blur()
    }
    document.addEventListener('visibilitychange', hidden)
    return () => document.removeEventListener('visibilitychange', hidden)
  }, [])
}
