import { cleanup, fireEvent, render, waitFor } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { FakeBackend } from '../fakeBackend'
import { appState, control } from '../testing'

afterEach(cleanup)

// The wheel's step and direction matter only while it turns the knob (owner, 2026-12-12).
it('holds the knob step and invert while the wheel is off', async () => {
  const backend = new FakeBackend()
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await waitFor(() => control('wheel.invert', 'switch'))
  expect((control('wheel.invert', 'switch') as HTMLInputElement).disabled).toBe(false)
  expect((control('wheel.notches.per.step', 'textbox') as HTMLInputElement).disabled).toBe(false)
  fireEvent.click(control('wheel.action-none', 'radio'))
  await waitFor(() => expect((control('wheel.invert', 'switch') as HTMLInputElement).disabled).toBe(true))
  expect((control('wheel.notches.per.step', 'textbox') as HTMLInputElement).disabled).toBe(true)
})
