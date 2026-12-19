import { useEffect } from 'react'

/**
 * Clears the focus when the page is hidden behind CarPlay, so no stray focus ring shows on return.
 *
 * The window restores the old focus when the page shows again.
 * After a key such as F1, Chromium then rings that button as if Tab had reached it.
 * Tab still rings what it reaches.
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
