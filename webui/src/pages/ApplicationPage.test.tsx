import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import type { AppState } from '../api'
import { absent, appState, control } from '../testing'

afterEach(cleanup)

/** The shell on the Application page, once the settings are in. */
async function application(backend = new FakeBackend(), state: Partial<AppState> = {}) {
  render(<Shell state={appState({ phase: 'active', canShowCarPlay: true, ...state })} backend={backend} />)
  fireEvent.click(control('tab-application', 'tab'))
  await screen.findByTestId('app-skin-classic')
  return backend
}

/** A backend whose saved skin is Classic, for its tints. */
function classic() {
  const backend = new FakeBackend()
  backend.data.values['ui.skin'] = 'classic'
  return backend
}

describe('Application page: skin and accent', () => {
  // Fluent is the default since 1.2.3 (owner, 2026-12-05).
  it('shows Fluent until a skin is chosen, and saves the one chosen', async () => {
    const backend = await application()
    expect(control('app-skin-fluent', 'radio').getAttribute('aria-checked')).toBe('true')

    fireEvent.click(control('app-skin-classic', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'ui.skin': 'classic' }]))
  })

  // Fluent is light or dark, or Windows' app mode; Classic's six tints are not offered there (owner, 2026-12-01).
  it('offers Fluent System, Light, and Dark as its theme, and saves ui.theme', async () => {
    const backend = new FakeBackend()
    backend.data.values['ui.skin'] = 'fluent'
    await application(backend)

    expect(absent('app-tint-black')).toBe(true)
    expect(control('app-theme-system', 'radio').getAttribute('aria-checked')).toBe('true')

    fireEvent.click(control('app-theme-dark', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'ui.theme': 'dark' }]))
  })

  it('offers no Fluent theme in Classic', async () => {
    await application(classic())

    expect(absent('app-theme-system')).toBe(true)
  })

  it('shows the accent in use until one is chosen, and saves the one chosen', async () => {
    const backend = await application()
    expect(control('app-accent-52c4ff', 'radio').getAttribute('aria-checked')).toBe('true')

    fireEvent.click(control('app-accent-ff9f0a', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'ui.accent': '#ff9f0a' }]))
  })

  // The accent colours the pages only and applies at once; the HUD keeps its blue (owner, 2026-12-01).
  it('marks no restart beside the accent', async () => {
    await application(new FakeBackend(), { restartPending: ['ui.accent'] })

    const row = control('app-accent-ff9f0a', 'radio').closest('.row')!
    expect(row.querySelector('[data-testid="restart-mark"]')).toBeNull()
  })
})

describe('Application page', () => {
  it('has Application and About as tabs, and no Experiments', async () => {
    await application()

    expect(control('tab-about', 'tab')).toBeTruthy()
    expect(absent('tab-experiments')).toBe(true)
    expect(control('tab-application', 'tab').getAttribute('aria-selected')).toBe('true')
  })

  it('shows slate until a theme is chosen, and saves the one chosen', async () => {
    const backend = await application(classic())
    expect(control('app-tint-slate', 'radio').getAttribute('aria-checked')).toBe('true')

    fireEvent.click(control('app-tint-black', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'ui.tint': 'black' }]))
  })

  it('shows the saved tint', async () => {
    const backend = classic()
    backend.data.values['ui.tint'] = 'teal'
    await application(backend)

    expect(control('app-tint-teal', 'radio').getAttribute('aria-checked')).toBe('true')
  })

  it('offers no warm tint', async () => {
    await application()

    expect(absent('app-tint-warm')).toBe(true)
  })

  it('saves white, the light theme, when it is chosen', async () => {
    const backend = await application(classic())

    fireEvent.click(control('app-tint-white', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'ui.tint': 'white' }]))
  })

  it('saves dracula, the purple dark theme, when it is chosen', async () => {
    const backend = await application(classic())

    fireEvent.click(control('app-tint-dracula', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'ui.tint': 'dracula' }]))
  })
})
