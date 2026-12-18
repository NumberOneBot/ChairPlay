import { cleanup, fireEvent, render } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { ControlsScreen } from './ControlsScreen'
import { appState, control } from './testing'
import { FakeBackend } from './fakeBackend'

afterEach(cleanup)

// Owner 2026-12-19: Maps, Media and Phone, a car's NAV, MEDIA and PHONE keys, open their CarPlay screens.
describe('ControlsScreen screen keys', () => {
  it('sends each screen key as its action, pressed and released', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState({ canShowCarPlay: true })} backend={backend} />)
    for (const action of ['maps', 'media.screen', 'phone']) {
      const key = control(`control-${action}`, 'button')
      fireEvent.pointerDown(key)
      fireEvent.pointerUp(key)
    }
    expect(backend.controls).toEqual([
      'maps down', 'maps up', 'media.screen down', 'media.screen up', 'phone down', 'phone up',
    ])
  })
})
