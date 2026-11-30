import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { appState } from '../testing'
import { FakeBackend } from '../fakeBackend'

afterEach(cleanup)

// The units are set on the AltScreen page; the live speed that follows them reads on the GPS page.
it('saves speed units and converts the live speed without reconnecting', async () => {
  const backend = new FakeBackend()
  backend.data.values['gps.enabled'] = 'true'
  backend.data.applies['gps.units'] = 'now'
  render(<Shell state={appState({ phase: 'active', gps: {
    position: [50, 30], heading: 90, speed: 161, rpm: 3000, gear: 'D3', throttle: 0.2, brake: 0,
    keyboard: true, gamepad: false, listening: true, sentences: [], sent: 1,
  } })} backend={backend} />)
  const units = async (unit: string) => {
    fireEvent.click(screen.getByRole('tab', { name: 'AltScreen' }))
    fireEvent.click(await screen.findByTestId(`gauges-units-${unit}`))
    fireEvent.click(screen.getByRole('tab', { name: 'GPS' }))
  }
  fireEvent.click(screen.getByRole('tab', { name: 'AltScreen' }))
  expect((await screen.findByTestId('gauges-units-metric')).getAttribute('aria-checked')).toBe('true')
  await units('imperial')
  await waitFor(() => expect(backend.saved).toEqual([{ 'gps.units': 'imperial' }]))
  await screen.findByText(/100 mph/)
  await units('metric')
  await waitFor(() => expect(backend.saved.at(-1)).toEqual({ 'gps.units': 'metric' }))
  await screen.findByText(/161 km\/h/)
})
