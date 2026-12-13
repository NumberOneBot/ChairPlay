import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { appState, control } from '../testing'

afterEach(cleanup)

// car.button: blank in the file is on, as the app reads it; the switch saves it for the next connection.
it('the car button switch is on while blank and saves off without reconnecting', async () => {
  const backend = new FakeBackend()
  render(<Shell state={appState({ phase: 'active', canShowCarPlay: true })} backend={backend} />)
  fireEvent.click(control('tab-carplay', 'tab'))
  await screen.findAllByRole('radiogroup')
  const toggle = control('carplay-car-button', 'switch') as HTMLInputElement
  expect(toggle.checked).toBe(true)

  fireEvent.click(toggle)
  await waitFor(() => expect(backend.saved).toEqual([{ 'car.button': 'false' }]))
  expect(backend.reconnects).toBe(0)
})

// car.button.back (owner, 2026-12-13): off by default, saved at once; held while the car button is off.
it('Back leaves CarPlay is off by default, saves on, and is held while the car button is off', async () => {
  const backend = new FakeBackend()
  render(<Shell state={appState({ phase: 'active', canShowCarPlay: true })} backend={backend} />)
  fireEvent.click(control('tab-carplay', 'tab'))
  await screen.findAllByRole('radiogroup')
  const back = control('carplay-car-back', 'switch') as HTMLInputElement
  expect(back.checked).toBe(false)
  expect(back.disabled).toBe(false)

  fireEvent.click(back)
  await waitFor(() => expect(backend.saved).toEqual([{ 'car.button.back': 'true' }]))

  fireEvent.click(control('carplay-car-button', 'switch'))
  await waitFor(() => expect(back.disabled).toBe(true))
})
