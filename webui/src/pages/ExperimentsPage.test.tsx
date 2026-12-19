import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { AppState } from '../api'
import { Shell } from '../shell/Shell'
import { absent, appState, control } from '../testing'
import { FakeBackend } from '../fakeBackend'

afterEach(cleanup)

const live = { phase: 'active', canShowCarPlay: true } as const

/** The shell on the Application page, once the settings are in. */
async function experiments(state: AppState = appState(live), backend = new FakeBackend()) {
  render(<Shell state={state} backend={backend} />)
  await waitFor(() => control('tab-application', 'tab'))
  fireEvent.click(control('tab-application', 'tab'))
  // A page shows once the settings are in.
  await waitFor(() => control('log-level-info', 'radio'))
  return backend
}

/** The size a folder button shows under it. */
const size = (folder: string) => screen.getByTestId(`folder-${folder}-size`).textContent

/** A backend whose settings have the AltScreen on, which the demos play on. */
function altscreenOn() {
  const backend = new FakeBackend()
  backend.data = { ...backend.data, values: { ...backend.data.values, 'altscreen.enabled': 'true' } }
  return backend
}

/** A demo's key, by its kind. */
const button = (kind: string) => control(`hud-demo-${kind}`, 'button') as HTMLButtonElement

describe('Experiments page', () => {
  // The HUD's demos play on the AltScreen, for watching its maneuvers and lanes without an iPhone.
  it('plays the HUD demos on the AltScreen', async () => {
    const backend = await experiments(appState(live), altscreenOn())

    fireEvent.click(button('maneuvers'))
    fireEvent.click(button('lanes'))
    fireEvent.click(button('gauges'))

    await waitFor(() => expect(backend.demos).toEqual(['maneuvers', 'lanes', 'gauges']))
  })

  it('stops the demo playing', async () => {
    const backend = await experiments(appState({ ...live, demo: { playing: 'lanes', available: true } }), altscreenOn())

    fireEvent.click(button('lanes'))

    await waitFor(() => expect(backend.demos).toEqual([null]))
  })

  // Unticked on its page, the AltScreen is off, though this connection still has it: no demo to start; one playing
  // can still be stopped.
  it('starts no demo while the AltScreen is turned off', async () => {
    const backend = await experiments(appState({ ...live, demo: { playing: 'lanes', available: true } }))

    expect(button('maneuvers').disabled).toBe(true)
    expect(button('lanes').disabled).toBe(false)
    fireEvent.click(button('lanes'))

    await waitFor(() => expect(backend.demos).toEqual([null]))
  })

  // The iPhone's route, song, call, and battery messages to a file in logs\, from the next start.
  it('turns the CarPlay data log on', async () => {
    const backend = await experiments()

    fireEvent.click(control('carplay-data-log', 'switch'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'log.carplay.data': 'true' }]))
  })

  // How much the app's log in the logs folder tells, at once; Trace adds DiPlay's packet-by-packet lines.
  it('sets the log level', async () => {
    const backend = await experiments()

    expect(control('log-level-info', 'radio').getAttribute('aria-checked')).toBe('true')
    fireEvent.click(control('log-level-trace', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'log.level': 'trace' }]))
  })

  it('opens the logs and screenshots folders', async () => {
    const backend = await experiments()

    fireEvent.click(control('folder-logs', 'button'))
    fireEvent.click(control('folder-screenshots', 'button'))

    expect(backend.opened).toEqual(['logs', 'screenshots'])
  })

  // The developer tools folder is there once the app reports a downloaded package, with its real size.
  it('shows the developer tools folder only once the app reports it, and opens it', async () => {
    const without = new FakeBackend()
    await experiments(appState(live), without)
    await waitFor(() => expect(without.folderSizeReads).toBe(1))
    expect(absent('folder-developer-tools')).toBe(true)
    cleanup()

    const backend = new FakeBackend()
    backend.sizes = { logs: 1536, developerTools: 16_680_000 }
    await experiments(appState(live), backend)
    await waitFor(() => expect(size('developer-tools')).toBe('15.9 MB'))
    fireEvent.click(control('folder-developer-tools', 'button'))

    expect(backend.opened).toEqual(['developer-tools'])
  })

  // Under each folder button, what the folder holds; an empty or missing one shows nothing.
  it("shows a folder's size, none for an empty one", async () => {
    const backend = new FakeBackend()
    backend.sizes = { logs: 1536, screenshots: 0 }
    await experiments(appState(live), backend)

    await waitFor(() => expect(size('logs')).toBe('1.50 KB'))
    expect(absent('folder-screenshots-size')).toBe(true)
  })

  // Adding the folders up walks every file in them: once as the page opens, not again while it stays open.
  it('reads the folder sizes as the page opens, and not again until it opens again', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      const backend = await experiments()
      await waitFor(() => expect(backend.folderSizeReads).toBe(1))

      await act(() => vi.advanceTimersByTimeAsync(30_000))
      expect(backend.folderSizeReads).toBe(1)

      fireEvent.click(control('tab-connection', 'tab'))
      fireEvent.click(control('tab-application', 'tab'))
      await waitFor(() => expect(backend.folderSizeReads).toBe(2))
    } finally {
      vi.useRealTimers()
    }
  })

  it('saves sharing the CarPlay picture', async () => {
    const backend = await experiments()

    fireEvent.click(control('integrations-picture', 'switch'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'bridge.picture': 'true' }]))
  })

  // The volume and brightness over the shared picture (owner, 2026-12-12): a pill by default, or a notch, or off; held
  // while the picture isn't shared.
  it('saves how the volume and brightness show over the shared picture, only while it is shared', async () => {
    const backend = new FakeBackend()
    await experiments(appState(live), backend)
    expect(control('integrations-osd-pill', 'radio').hasAttribute('disabled')).toBe(true)
    cleanup()

    const sharing = new FakeBackend()
    sharing.data = { ...sharing.data, values: { ...sharing.data.values, 'bridge.picture': 'true' } }
    await experiments(appState(live), sharing)
    expect(control('integrations-osd-pill', 'radio').getAttribute('aria-checked')).toBe('true')
    fireEvent.click(control('integrations-osd-notch', 'radio'))
    await waitFor(() => expect(sharing.saved).toEqual([{ 'bridge.osd': 'notch' }]))
  })

  // A game's controls work CarPlay without the GPS: the switch waits for nothing (owner, 2026-11-24).
  it('saves receiving telemetry from other apps, with the GPS off too', async () => {
    const backend = new FakeBackend()
    backend.data = { ...backend.data, values: { ...backend.data.values, 'gps.enabled': 'false' } }
    await experiments(appState(live), backend)

    const telemetry = control('integrations-telemetry', 'switch') as HTMLInputElement
    expect(telemetry.disabled).toBe(false)
    fireEvent.click(telemetry)

    await waitFor(() => expect(backend.saved).toEqual([{ 'bridge.telemetry': 'true' }]))
  })

  it('waits for the AltScreen', async () => {
    await experiments(appState({ ...live, demo: { playing: null, available: false } }))

    expect(button('maneuvers').disabled).toBe(true)
  })
})
