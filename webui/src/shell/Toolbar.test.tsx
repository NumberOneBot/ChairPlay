import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { absent, appState, control } from '../testing'
import { FakeBackend } from '../fakeBackend'
import { Shell } from './Shell'

afterEach(cleanup)

const button = (testId: string) => control(testId, 'button') as HTMLButtonElement
const live = { phase: 'active', canShowCarPlay: true } as const

describe('Shell toolbar', () => {
  it('before the Wi-Fi is set, Connect and the windows are off', () => {
    render(<Shell state={appState({ phase: 'setup' })} backend={new FakeBackend()} />)

    expect(button('tb-connect').disabled).toBe(true)
    for (const name of ['carplay', 'altscreen', 'controls']) {
      expect(button('tb-' + name).disabled).toBe(true)
    }
    expect(absent('tb-reconnect')).toBe(true)
  })

  it('connects from idle', () => {
    const backend = new FakeBackend()
    render(<Shell state={appState({ phase: 'idle' })} backend={backend} />)

    fireEvent.click(button('tb-connect'))

    expect(backend.connects).toBe(1)
    expect(absent('tb-disconnect')).toBe(true)
  })

  // Reconnect and Disconnect take Connect's place from the bring-up's start, so a stuck one can be ended.
  it('reconnects or disconnects while connecting and connected', () => {
    for (const phase of ['starting', 'calling', 'joining', 'retrying', 'active'] as const) {
      const backend = new FakeBackend()
      render(<Shell state={appState({ phase })} backend={backend} />)

      expect(absent('tb-connect')).toBe(true)
      fireEvent.click(button('tb-reconnect'))
      fireEvent.click(button('tb-disconnect'))

      expect([backend.reconnects, backend.disconnects]).toEqual([1, 1])
      cleanup()
    }
  })

  it('shows CarPlay with a session, and not without one', () => {
    const backend = new FakeBackend()
    render(<Shell state={appState(live)} backend={backend} />)

    fireEvent.click(button('tb-carplay'))
    expect(backend.shown).toEqual(['carplay'])
    cleanup()

    render(<Shell state={appState({ phase: 'calling' })} backend={backend} />)
    expect(button('tb-carplay').disabled).toBe(true)
  })

  // A tab never shows CarPlay itself: the app shows it in ChairPlay's window.
  it('shows CarPlay in the window from a browser tab', () => {
    const backend = new FakeBackend()
    render(<Shell state={appState({ ...live, embedded: false })} backend={backend} />)

    expect(button('tb-carplay').disabled).toBe(false)
    fireEvent.click(button('tb-carplay'))

    expect(backend.shown).toEqual(['carplay'])
  })

  it('shows and hides the windows, pressed while shown', () => {
    const backend = new FakeBackend()
    const windows = { altscreen: { available: true, visible: true }, controls: { available: true, visible: false } }
    render(<Shell state={appState({ ...live, windows })} backend={backend} />)

    expect(button('tb-altscreen').getAttribute('aria-pressed')).toBe('true')
    expect(button('tb-controls').getAttribute('aria-pressed')).toBe('false')
    fireEvent.click(button('tb-altscreen'))
    fireEvent.click(button('tb-controls'))

    expect(backend.windows).toEqual([
      { name: 'altscreen', visible: false },
      { name: 'controls', visible: true },
    ])
  })

  it('keeps the AltScreen button off while the AltScreen is turned off', () => {
    const windows = { altscreen: { available: false, visible: false }, controls: { available: true, visible: true } }
    render(<Shell state={appState({ ...live, windows })} backend={new FakeBackend()} />)

    expect(button('tb-altscreen').disabled).toBe(true)
  })

  it('says in the toolbar when changes wait for a restart', () => {
    const state = appState({ ...live, restartPending: ['altscreen.enabled', 'display.width', 'display.height'] })
    render(<Shell state={state} backend={new FakeBackend()} />)

    expect(control('restart-mark', 'img')).toBeTruthy()
    // The same sign as a setting's that waits for a restart, not the Reconnect button's.
    expect(within(screen.getByRole('banner')).getByTestId('restart-mark')).toBeTruthy()
  })

  it('has no Restart needed while nothing waits for one', () => {
    render(<Shell state={appState(live)} backend={new FakeBackend()} />)

    expect(absent('restart-mark')).toBe(true)
    expect(absent('reconnect-mark')).toBe(true)
  })

  // A change for the next connection lights the bar's Reconnect button, with no mark of its own (owner, 2026-11-12).
  it('lights Reconnect in the toolbar when changes wait for the next connection', () => {
    render(<Shell state={appState({ ...live, reconnectPending: ['display.physical.width.mm'] })} backend={new FakeBackend()} />)

    const bar = within(screen.getByRole('banner'))
    expect(control('tb-reconnect', 'button').dataset.pending).toBe('true')
    expect(bar.queryByTestId('reconnect-mark')).toBeNull()
    expect(bar.queryByTestId('restart-mark')).toBeNull()
  })

  it('leaves Reconnect unlit while nothing waits for the next connection', () => {
    render(<Shell state={appState(live)} backend={new FakeBackend()} />)

    expect(control('tb-reconnect', 'button').dataset.pending).toBeUndefined()
  })
})
