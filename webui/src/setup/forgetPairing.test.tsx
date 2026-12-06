import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import type { AppState } from '../api'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { absent, appState, control } from '../testing'
import { ALL_FEATURES, setPlatform, WINDOWS } from '../i18n/platform'

afterEach(() => {
  cleanup()
  setPlatform(WINDOWS)
})

/** Set up and idle, with [pairedIphone] paired with this PC. */
function paired(pairedIphone: string | null, setupDone: boolean, setup: Partial<AppState['setup']> = {}): AppState {
  const base = appState({
    phase: 'idle',
    setupDone,
    wifi: { ssid: 'ChairPlay-5G', security: 'WPA_WPA2', passphraseSet: true },
  })
  return { ...base, setup: { ...base.setup, mfiPresent: true, firewall: 'present', pairedIphone, pcWifi: 'ChairPlay-5G', ...setup } }
}

describe('Pair the iPhone after Forget', () => {
  // ChairPlay removes the pairing on the PC; the iPhone keeps its own until its user forgets this PC there.
  it('asks to forget this PC on the iPhone, pairs with Pair, and is done once the iPhone is paired again', async () => {
    const backend = new FakeBackend()
    const { rerender } = render(<Shell state={paired('Iphone15', true)} backend={backend} />)
    await screen.findAllByRole('switch')
    fireEvent.click(control('tab-connection', 'tab'))
    fireEvent.click(control('connection-forget', 'button'))
    expect(backend.forgets).toBe(1)

    rerender(<Shell state={paired(null, false, { pairAgain: true })} backend={backend} />)
    control('setup-pair-again', 'generic')
    fireEvent.click(control('setup-pair', 'button'))
    expect(backend.pairs).toBe(1)

    rerender(<Shell state={paired('iPhone', false)} backend={backend} />)
    expect(absent('setup-pair')).toBe(true)
  })

  // ChairPlay removes the pairing on this PC itself, so Windows lists the iPhone again only once Pair paired it.
  it('stays open while the app still waits for Pair, though Windows lists the iPhone', async () => {
    render(<Shell state={paired('Iphone15', false, { pairAgain: true })} backend={new FakeBackend()} />)
    await screen.findByTestId('setup-skip')
    control('setup-pair', 'button')
  })

  it('is done on a first start with the iPhone already paired', async () => {
    render(<Shell state={paired('Iphone15', false)} backend={new FakeBackend()} />)
    await screen.findByTestId('setup-skip')
    expect(absent('setup-pair')).toBe(true)
  })

  // Where ChairPlay's own LE pairing is off (owner, 2026-12-06), the step sends to the system's Bluetooth settings.
  it('opens the Bluetooth settings where ChairPlay does not pair the iPhone itself', async () => {
    setPlatform({ ...WINDOWS, features: ALL_FEATURES.filter((it) => it !== 'iphoneNotifications') })
    render(<Shell state={paired(null, false)} backend={new FakeBackend()} />)
    await screen.findByTestId('setup-skip')
    expect(absent('setup-pair')).toBe(true)
    control('setup-pair-bluetooth', 'button')
  })
})

describe('Pair again, on the Connection page', () => {
  // An iPhone paired before ChairPlay paired it itself has no LE pairing, which its notifications need.
  it('is offered for an iPhone whose notifications need it paired again, and forgets it', async () => {
    const backend = new FakeBackend()
    render(<Shell state={paired('Iphone15', true, { notifications: 'unpaired' })} backend={backend} />)
    await screen.findAllByRole('switch')
    fireEvent.click(control('tab-connection', 'tab'))
    fireEvent.click(control('pair-again', 'button'))
    expect(backend.forgets).toBe(1)
  })

  it('is not offered while the notifications come in', async () => {
    render(<Shell state={paired('Iphone15', true, { notifications: 'receiving' })} backend={new FakeBackend()} />)
    await screen.findAllByRole('switch')
    fireEvent.click(control('tab-connection', 'tab'))
    expect(absent('pair-again')).toBe(true)
  })
})
