// Clear all at the end of the Keyboard page: every action down to its pinned keys in one save (owner, 2026-12-11).
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { appState, control } from '../testing'

afterEach(cleanup)

async function keyboard(backend: FakeBackend) {
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await screen.findByTestId('keys-clear-all')
  return control('keys-clear-all', 'button') as HTMLButtonElement
}

describe('Clear all keys', () => {
  it('waits while every action has its pinned keys alone', async () => {
    const backend = new FakeBackend()
    for (const action of Object.values(backend.bindings!.actions)) action.keys = [...action.fixed]
    expect((await keyboard(backend)).disabled).toBe(true)
  })

  it('leaves each action its pinned keys alone, in one save', async () => {
    const backend = new FakeBackend()
    const actions = backend.bindings!.actions
    for (const action of Object.values(actions)) action.keys = [...action.fixed]
    actions['key.home'].keys = ['F2', 'Joystick 1 Button 3']
    actions['key.media.next'].keys = ['MediaNext', 'F9']

    fireEvent.click(await keyboard(backend))

    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.home': '', 'key.media.next': 'MediaNext' }]))
  })
})
