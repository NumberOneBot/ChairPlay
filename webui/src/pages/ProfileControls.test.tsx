// The Input page's profiles: a list to choose one, a key deck to copy, rename, delete, restore, and clear it; held by
// another app, the list and the keys that would change its profile are locked (owner, 2026-12-11).
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { absent, appState, control } from '../testing'

afterEach(cleanup)

function backendWith(profile = 'Default', held = false) {
  const backend = new FakeBackend()
  Object.assign(backend.bindings!, { profiles: ['Default', 'ETS2'], profile, held })
  return backend
}

async function inputPage(backend: FakeBackend, state = appState()) {
  render(<Shell state={state} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await screen.findByTestId('profile-copy')
}

const disabled = (testId: string, role = 'button') => (control(testId, role) as HTMLButtonElement).disabled

describe('Input profiles', () => {
  it('chooses a profile from the list', async () => {
    const backend = backendWith()
    await inputPage(backend)
    fireEvent.change(control('profile', 'combobox'), { target: { value: 'ETS2' } })
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'input.profile': 'ETS2' }]))
  })

  it('copies and deletes the chosen profile', async () => {
    const backend = backendWith('ETS2')
    await inputPage(backend)
    fireEvent.click(control('profile-copy', 'button'))
    fireEvent.click(control('profile-delete', 'button'))
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'profile.copy': 'ETS2' }, { 'profile.delete': 'ETS2' }]))
  })

  it('keeps Default from being renamed or deleted', async () => {
    await inputPage(backendWith())
    expect(disabled('profile-rename')).toBe(true)
    expect(disabled('profile-delete')).toBe(true)
    expect(disabled('profile-copy')).toBe(false)
  })

  it('restores the defaults all at once on Default alone (owner, 2026-12-11)', async () => {
    const backend = backendWith('ETS2')
    backend.bindings!.actions['key.home'].keys = ['F2']
    await inputPage(backend)
    expect(disabled('keys-reset-all')).toBe(true)
  })

  it('renames in a field in the list’s place, focused with its name selected', async () => {
    const backend = backendWith('ETS2')
    await inputPage(backend)
    fireEvent.click(control('profile-rename', 'button'))
    const field = control('profile-name', 'textbox') as HTMLInputElement
    expect(absent('profile')).toBe(true)
    await waitFor(() => expect(document.activeElement).toBe(field))
    expect([field.selectionStart, field.selectionEnd]).toEqual([0, 'ETS2'.length])
    fireEvent.change(field, { target: { value: 'Trucks' } })
    fireEvent.keyDown(field, { key: 'Enter' })
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'profile.rename': 'ETS2', 'profile.to': 'Trucks' }]))
  })

  it('keeps the field, red, for a name the app refuses', async () => {
    const backend = backendWith('ETS2')
    backend.nextControlsOutcome = { ok: false, errors: { 'input.profile': 'Another profile is named Default' } }
    await inputPage(backend)
    fireEvent.click(control('profile-rename', 'button'))
    const field = control('profile-name', 'textbox')
    fireEvent.change(field, { target: { value: 'default' } })
    fireEvent.keyDown(field, { key: 'Enter' })
    await waitFor(() => expect(control('profile-name', 'textbox').getAttribute('aria-invalid')).toBe('true'))
  })

  it('leaves the name as it was on Esc', async () => {
    const backend = backendWith('ETS2')
    await inputPage(backend)
    fireEvent.click(control('profile-rename', 'button'))
    fireEvent.change(control('profile-name', 'textbox'), { target: { value: 'Trucks' } })
    fireEvent.keyDown(control('profile-name', 'textbox'), { key: 'Escape' })
    await waitFor(() => control('profile', 'combobox'))
    expect(backend.controlsSaved).toEqual([])
  })

  it('locks the list, Rename, Delete, and the global switches while another app holds the profile', async () => {
    await inputPage(backendWith('ETS2', true))
    expect(disabled('profile', 'combobox')).toBe(true)
    expect(disabled('profile-rename')).toBe(true)
    expect(disabled('profile-delete')).toBe(true)
    expect(screen.getByTestId('profile-held')).toBeTruthy()
    expect(disabled('global-joysticks', 'switch')).toBe(true)
    expect(disabled('held-screen-lock', 'switch')).toBe(true)
    expect(absent('profile-locked')).toBe(true)
  })

  it('shows the lock while the held profile is kept to fewer keys (owner, 2026-12-17)', async () => {
    const state = appState()
    state.controls = { ...state.controls!, profileHeld: true, profileLocked: true }
    await inputPage(backendWith('ETS2', true), state)
    expect(control('profile-locked', 'img')).toBeTruthy()
  })
})
