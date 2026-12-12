import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { absent, appState, control } from '../testing'
import { FakeBackend } from '../fakeBackend'
import { sectionOf } from './sections'
import { Shell } from './Shell'

afterEach(cleanup)

const button = (testId: string) => control(testId, 'button') as HTMLButtonElement
const live = { phase: 'active', canShowCarPlay: true } as const

describe('Waiting screen', () => {
  // Connecting on its own, the app shows black, not the settings.
  it('shows the waiting screen instead of the settings while the app connects on its own', () => {
    render(<Shell state={appState({ phase: 'calling', waiting: true })} backend={new FakeBackend()} />)

    expect(screen.queryByRole('tablist')).toBeNull()
    expect(absent('tb-connect')).toBe(true)
  })

  // The hidden view keeps its last frame and shows it again as it comes back: under CarPlay it must be the settings, or
  // the waiting screen flashes as they first open (owner, 2026-12-11).
  it('draws the settings, not the waiting screen, while CarPlay covers the window', () => {
    render(<Shell state={appState({ ...live, screen: 'carplay', waiting: true })} backend={new FakeBackend()} />)

    expect(absent('waiting-settings')).toBe(true)
    expect(screen.queryByRole('tablist')).not.toBeNull()
  })

  it('opens the settings when asked', () => {
    const backend = new FakeBackend()
    render(<Shell state={appState({ phase: 'starting', waiting: true })} backend={backend} />)

    fireEvent.click(button('waiting-settings'))

    expect(backend.shown).toEqual(['settings'])
  })
})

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

  it('puts the log settings on Application, whatever their key starts with', () => {
    expect(sectionOf('altscreen.card.area')).toBe('altscreen')
    expect(sectionOf('log.level')).toBe('application')
    expect(sectionOf('updates.check.on.start')).toBe('about')
  })

  // Typing into the iPhone is set beside the key bindings, so the bar's list of what waits names that page.
  it('puts the keyboard text input on Keyboard', () => {
    expect(sectionOf('keyboard.text.input')).toBe('keyboard')
  })

  // The bar names Application for the settings browser's port and network, which wait for a restart.
  it("puts the app's own settings on Application", () => {
    for (const key of ['ui.tint', 'ui.port', 'ui.network', 'window.always.on.top',
      'window.front.on.call', 'altscreen.always.on.top', 'controls.always.on.top']) {
      expect(sectionOf(key)).toBe('application')
    }
    expect(sectionOf('window.width')).toBe('carplay')
    expect(sectionOf('altscreen.width')).toBe('altscreen')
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

describe('Section list', () => {
  // The tab already chosen takes its page back to the top; another tab only opens its page (owner, 2026-11-12).
  it('scrolls the page to the top when its own tab is clicked again', () => {
    render(<Shell state={appState(live)} backend={new FakeBackend()} />)
    fireEvent.click(control('tab-keyboard', 'tab'))
    const page = screen.getByRole('tabpanel')
    const scrollTo = vi.fn()
    page.scrollTo = scrollTo as typeof page.scrollTo

    fireEvent.click(control('tab-audio', 'tab'))
    expect(scrollTo).not.toHaveBeenCalled()

    fireEvent.click(control('tab-audio', 'tab'))
    expect(scrollTo).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' })
  })

  // Every page opens at its top, not where the page before it was scrolled to (owner, 2026-11-12).
  it('opens each page at its top', () => {
    render(<Shell state={appState(live)} backend={new FakeBackend()} />)
    const page = screen.getByRole('tabpanel')
    let top = 300
    Object.defineProperty(page, 'scrollTop', { configurable: true, get: () => top, set: (value: number) => { top = value } })

    fireEvent.click(control('tab-keyboard', 'tab'))

    expect(top).toBe(0)
  })

  // The input page draws its bindings in the click's own pass, as other pages their settings: no blank one between.
  it('opens the input page with its bindings at once', async () => {
    render(<Shell state={appState(live)} backend={new FakeBackend()} />)
    await act(async () => {})

    fireEvent.click(control('tab-keyboard', 'tab'))

    expect(screen.getByTestId('chip-key.home-0')).toBeTruthy()
  })
})

describe('Shell', () => {
  // Every page stays open while the iPhone connects: the attempt tells the app which values it read, so a change it has
  // already read is marked to wait for the next connection, as on Connection, Audio, and Keyboard (owner, 2026-11-12).
  it('keeps the CarPlay and AltScreen pages open while the iPhone connects', async () => {
    const inert = (element: HTMLElement) => element.closest('[inert]') !== null
    for (const phase of ['starting', 'calling', 'joining', 'retrying'] as const) {
      render(<Shell state={appState({ phase, canShowCarPlay: true })} backend={new FakeBackend()} />)
      await waitFor(() => control('wifi.ssid', 'textbox'))

      fireEvent.click(control('tab-carplay', 'tab'))
      expect(inert(control('display.fps-60', 'radio')), `${phase} CarPlay`).toBe(false)
      fireEvent.click(control('tab-altscreen', 'tab'))
      expect(inert(control('altscreen-enabled', 'switch')), `${phase} AltScreen`).toBe(false)
      cleanup()
    }
  })

  it('lets the pages the connection reads change once it is made, or when there is none', async () => {
    for (const phase of ['active', 'idle'] as const) {
      render(<Shell state={appState({ phase, canShowCarPlay: phase === 'active' })} backend={new FakeBackend()} />)
      await waitFor(() => control('wifi.ssid', 'textbox'))
      fireEvent.click(control('tab-carplay', 'tab'))

      expect(document.querySelector('[inert]')).toBeNull()
      cleanup()
    }
  })

  it('opens on Connection and switches pages from the section list', () => {
    render(<Shell state={appState(live)} backend={new FakeBackend()} />)

    expect(control('tab-connection', 'tab').getAttribute('aria-selected')).toBe('true')

    fireEvent.click(control('tab-audio', 'tab'))

    expect(control('tab-audio', 'tab').getAttribute('aria-selected')).toBe('true')
    expect(control('tab-connection', 'tab').getAttribute('aria-selected')).toBe('false')
  })

  it('shows CarPlay on Escape when it can', () => {
    const backend = new FakeBackend()
    render(<Shell state={appState(live)} backend={backend} />)

    fireEvent.keyDown(window, { key: 'Escape' })

    expect(backend.shown).toEqual(['carplay'])
  })

  // The settings have the keyboard while they show: the app's own keys (F11, F12 and such) still reach it, as pressed
  // on the window, and the app keeps the arrows, Enter and the like to the page. What is typed in a field stays there.
  it("hands the app's keys on, not what is typed in a field", async () => {
    const backend = new FakeBackend()
    render(<Shell state={appState(live)} backend={backend} />)

    fireEvent.keyDown(window, { code: 'F11', key: 'F11' })
    fireEvent.keyDown(window, { code: 'F11', key: 'F11', repeat: true })
    fireEvent.keyUp(window, { code: 'F11', key: 'F11' })
    fireEvent.keyDown(window, { code: 'Equal', key: '=', shiftKey: true })
    fireEvent.keyDown(window, { code: 'KeyF', key: 'f' })
    fireEvent.keyDown(window, { code: 'ShiftLeft', key: 'Shift', shiftKey: true })
    await waitFor(() => control('wifi.ssid', 'textbox'))
    const field = control('wifi.ssid', 'textbox')
    fireEvent.keyDown(field, { code: 'Minus', key: '-' })
    fireEvent.keyDown(field, { code: 'KeyF', key: 'f' })
    fireEvent.keyDown(field, { code: 'F12', key: 'F12' })

    expect(backend.keys).toEqual([
      'F11 press settings',
      'F11 repeat settings',
      'F11 release settings',
      'Shift+Equal press settings',
      'F press settings',
      'F12 press settings',
    ])
  })

  it('leaves Escape alone without a session, or when a page used it', () => {
    const backend = new FakeBackend()
    render(<Shell state={appState({ phase: 'calling' })} backend={backend} />)
    fireEvent.keyDown(window, { key: 'Escape' })
    cleanup()

    render(<Shell state={appState(live)} backend={backend} />)
    const used = new KeyboardEvent('keydown', { key: 'Escape', cancelable: true })
    used.preventDefault()
    window.dispatchEvent(used)

    expect(backend.shown).toEqual([])
  })
})
