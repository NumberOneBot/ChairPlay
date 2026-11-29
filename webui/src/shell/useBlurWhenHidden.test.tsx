import { act, cleanup, render } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { useBlurWhenHidden } from './useBlurWhenHidden'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

// The window gives the page the keyboard back where it was as it shows again: after F1 that was a focus ring on the
// button CarPlay was shown by. Hidden, the page keeps no focus to give back.
it('the focused element loses the focus as the page is hidden', () => {
  function Page() {
    useBlurWhenHidden()
    return <button type="button" data-testid="b">x</button>
  }
  const view = render(<Page />)
  const button = view.getByTestId('b')
  button.focus()
  expect(document.activeElement).toBe(button)

  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
  act(() => { document.dispatchEvent(new Event('visibilitychange')) })

  expect(document.activeElement).not.toBe(button)
})
