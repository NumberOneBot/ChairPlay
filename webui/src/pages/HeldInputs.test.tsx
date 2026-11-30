import { cleanup, fireEvent, render, waitFor } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { FakeBackend } from '../fakeBackend'
import { appState, control } from '../testing'

afterEach(cleanup)

it.each(['joystick.repeat.delay', 'joystick.repeat.rate'])('saves %s from its field', async (key) => {
  const backend = new FakeBackend()
  render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await waitFor(() => control(key, 'textbox'))
  fireEvent.change(control(key, 'textbox'), { target: { value: '250' } })
  fireEvent.blur(control(key, 'textbox'))
  await waitFor(() => expect(backend.controlsSaved).toEqual([{ [key]: '250' }]))
})
