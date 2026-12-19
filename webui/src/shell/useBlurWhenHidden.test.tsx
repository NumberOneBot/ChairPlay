import { act, cleanup, render } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { useBlurWhenHidden } from './useBlurWhenHidden'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

// Otherwise the button that showed CarPlay gets a focus ring when the page comes back.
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
