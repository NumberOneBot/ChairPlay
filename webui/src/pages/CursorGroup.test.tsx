// A game's cockpit cursor on the Input page (owner, 2026-12-12): its group shows, first, only in a profile that binds
// Cursor, which says the game gets none of its inputs in the cursor mode; Move takes a gamepad's stick whole.
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { absent, appState, control } from '../testing'

afterEach(cleanup)

function backendWith(profile: string, cursor: string[] = []) {
  const backend = new FakeBackend()
  Object.assign(backend.bindings!, { profiles: ['Default', 'ETS2', 'ETS2 Cursor'], profile, held: false })
  backend.bindings!.actions['key.cursor'].keys = cursor
  return backend
}

async function inputPage(backend: FakeBackend) {
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await screen.findByTestId('profile-copy')
}

it('leaves the cursor out of a profile that does not bind it', async () => {
  await inputPage(backendWith('ETS2'))
  expect(absent('add-key.cursor')).toBe(true)
  expect(absent('cursor-profile')).toBe(true)
})

it('shows the cursor in a profile that binds it, and says the game gets none of its inputs', async () => {
  await inputPage(backendWith('ETS2 Cursor', ['Mouse Right', 'Pad RB']))
  await screen.findByTestId('cursor-profile')
  control('add-key.cursor.move', 'button')
})

it.each([
  ['Pad RightY-', 'Pad RightStick'],
  ['Pad LeftX+', 'Pad LeftStick'],
])('binds a stick moved, %s, to Move whole as %s', async (captured, saved) => {
  const backend = backendWith('ETS2 Cursor', ['Pad RB'])
  await inputPage(backend)
  fireEvent.click(control('add-key.cursor.move', 'button'))
  await screen.findByTestId('input-wait')
  backend.captured(captured)
  await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.cursor.move': saved }]))
})
