import { cleanup, fireEvent, render, waitFor } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { FakeBackend } from '../fakeBackend'
import { appState, control } from '../testing'

afterEach(cleanup)

it('saves the global switch immediately and preserves the shared bindings', async () => {
  const backend = new FakeBackend()
  const before = structuredClone(backend.bindings!.actions)
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await waitFor(() => control('global-shortcuts', 'switch'))
  const toggle = control('global-shortcuts', 'switch')
  fireEvent.click(toggle)
  await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'global.enabled': 'true' }]))
  expect(backend.bindings!.actions).toEqual(before)
  fireEvent.click(toggle)
  await waitFor(() => expect(backend.controlsSaved.at(-1)).toEqual({ 'global.enabled': 'false' }))
  expect(backend.bindings!.actions).toEqual(before)
  expect(backend.reconnects).toBe(0)
})

// Its own input switches it from a game: the page follows the app's state, not only what it loaded.
it('moves the gamepad and wheel switch as the app switches it', async () => {
  const backend = new FakeBackend()
  const state = appState()
  const { rerender } = render(<Shell state={state} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await waitFor(() => control('global-joysticks', 'switch'))
  expect((control('global-joysticks', 'switch') as HTMLInputElement).checked).toBe(false)
  rerender(<Shell state={{ ...state, controls: { ...state.controls!, globalJoysticks: true } }} backend={backend} />)
  await waitFor(() => expect((control('global-joysticks', 'switch') as HTMLInputElement).checked).toBe(true))
})

// Owner 2026-12-16: on by default, saved at once.
it('saves the held profile screen lock at once', async () => {
  const backend = new FakeBackend()
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await waitFor(() => control('held-screen-lock', 'switch'))
  const toggle = control('held-screen-lock', 'switch') as HTMLInputElement
  expect(toggle.checked).toBe(true)
  fireEvent.click(toggle)
  await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'held.screen.lock': 'false' }]))
  fireEvent.click(toggle)
  await waitFor(() => expect(backend.controlsSaved.at(-1)).toEqual({ 'held.screen.lock': 'true' }))
})

it('saves the gamepad and wheel switch at once', async () => {
  const backend = new FakeBackend()
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await waitFor(() => control('global-joysticks', 'switch'))
  const toggle = control('global-joysticks', 'switch')
  fireEvent.click(toggle)
  await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'global.joysticks': 'true' }]))
  fireEvent.click(toggle)
  await waitFor(() => expect(backend.controlsSaved.at(-1)).toEqual({ 'global.joysticks': 'false' }))
})
