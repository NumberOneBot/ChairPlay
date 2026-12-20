import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { AppState } from './api'
import { App } from './App'
import { FakeBackend } from './fakeBackend'
import { setPlatform, supports, WINDOWS } from './i18n/platform'
import { absent, appState, control } from './testing'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  history.replaceState(null, '', '/')
  document.documentElement.removeAttribute('data-tint')
  setPlatform(WINDOWS)
})

/**
 * Opens the app at [address] with [state] on its event stream, and records the actions the page asks for.
 *
 * Keyboard focus reports and Connection's setup checks are left out: every page sends them.
 */
function open(address: string, state: AppState) {
  const posts: string[] = []
  const settings = new FakeBackend().data
  vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
    if (init.method === 'POST' && url !== '/api/keyboard-focus' && url !== '/api/setup-check') posts.push(url)
    return new Response(JSON.stringify(url === '/api/settings' ? settings : {}), { status: 200 })
  })
  let source: { onmessage: ((event: MessageEvent) => void) | null } | undefined
  vi.stubGlobal('EventSource', class {
    onmessage: ((event: MessageEvent) => void) | null = null
    onerror: (() => void) | null = null
    constructor() {
      source = this
    }
    close() {}
  })
  history.replaceState(null, '', address)
  render(<App />)
  act(() => source!.onmessage!(new MessageEvent('message', { data: JSON.stringify(state) })))
  return posts
}

// ui.tint colors the settings. The controls window takes the state's controlsTint: black unless ui.tint.controls
// passes the tint on.
describe('the tint', () => {
  it('colours the settings with the state tint', () => {
    open('/', appState({ tint: 'teal', controlsTint: 'black' }))
    expect(document.documentElement.dataset.tint).toBe('teal')
  })

  it('colours the controls window with the state controls tint', () => {
    open('/controls', appState({ tint: 'teal', controlsTint: 'black' }))
    expect(document.documentElement.dataset.tint).toBe('black')
    cleanup()

    open('/controls', appState({ tint: 'teal', controlsTint: 'teal' }))
    expect(document.documentElement.dataset.tint).toBe('teal')
  })
})

// The pages pick their texts and parts by the system the state names (i18n/platform.tsx).
it('takes the system and its features from the state', () => {
  open('/', appState({ platform: 'linux', features: ['gameBridge'] }))

  expect(supports('gameBridge')).toBe(true)
  expect(supports('usbGps')).toBe(false)
})

// Before any state: an app that answers with an error offers its logs folder; one that is gone, nothing.
describe('no state yet', () => {
  /** Opens the page with its event stream failing and /api/state answered by [stateAnswer]; returns the posts' bodies. */
  async function failing(stateAnswer: () => Promise<Response>) {
    vi.useFakeTimers()
    const posts: unknown[] = []
    vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
      if (url === '/api/state') return stateAnswer()
      posts.push(JSON.parse(String(init.body)))
      return new Response('{}', { status: 200 })
    })
    let source: { onerror: (() => void) | null } | undefined
    vi.stubGlobal('EventSource', class {
      onmessage = null
      onerror: (() => void) | null = null
      constructor() {
        source = this
      }
      close() {}
    })
    render(<App />)
    act(() => source!.onerror!())
    await act(() => vi.advanceTimersByTimeAsync(2000))
    vi.useRealTimers()
    return posts
  }

  it('an app answering with an error offers its logs folder', async () => {
    const posts = await failing(async () => new Response('{"error":"internal error"}', { status: 500 }))

    fireEvent.click(control('failed-logs', 'button'))

    expect(posts).toEqual([{ place: 'logs' }])
  })

  it('an app that is gone offers nothing', async () => {
    await failing(() => Promise.reject(new TypeError('Failed to fetch')))

    expect(absent('failed-logs')).toBe(true)
  })
})

// ChairPlay's window opens the page at ?window; a browser tab opens it without.
describe('the window and a browser tab', () => {
  const live = { phase: 'active', canShowCarPlay: true, embedded: true } as const

  it('the window waits black while the app connects on its own; a tab shows the settings', () => {
    open('/?window', appState({ ...live, waiting: true }))
    expect(screen.queryByRole('button', { name: 'CarPlay' })).toBeNull()
    cleanup()

    open('/', appState({ ...live, waiting: true }))
    expect(screen.getByRole('button', { name: 'CarPlay' })).toBeTruthy()
  })

  it('Esc shows CarPlay from the window, not from a tab', () => {
    const fromWindow = open('/?window', appState(live))
    fireEvent.keyDown(window, { key: 'Escape' })
    expect(fromWindow).toEqual(['/api/screen'])
    cleanup()

    const fromTab = open('/', appState(live))
    fireEvent.keyDown(window, { key: 'Escape' })
    expect(fromTab).toEqual([])
  })

  it('Open asks the app to open the browser, from the window only', async () => {
    const fromWindow = open('/?window', appState(live))
    fireEvent.click(control('tab-application', 'tab'))
    await screen.findByTestId('browser-open')
    fireEvent.click(control('browser-open', 'button'))
    expect(fromWindow).toEqual(['/api/open-in-browser'])
    cleanup()

    open('/', appState(live))
    fireEvent.click(control('tab-application', 'tab'))
    await screen.findByTestId('browser-network')
    expect(absent('browser-open')).toBe(true)
  })
})
