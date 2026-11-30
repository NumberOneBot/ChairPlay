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
