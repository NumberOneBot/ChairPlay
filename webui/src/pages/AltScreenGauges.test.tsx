import { cleanup, fireEvent, render, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { appState, control } from '../testing'
import { FakeBackend } from '../fakeBackend'

afterEach(cleanup)

const live = { phase: 'active', canShowCarPlay: true } as const

/** The shell on the AltScreen page, once the settings are in; [values] are saved settings. */
async function altscreen(values: Record<string, string> = {}, settingsVersion = 0) {
  const backend = new FakeBackend()
  backend.data = { ...backend.data, values: { ...backend.data.values, ...values } }
  const view = render(<Shell state={appState({ ...live, settingsVersion })} backend={backend} />)
  await waitFor(() => control('tab-altscreen', 'tab'))
  fireEvent.click(control('tab-altscreen', 'tab'))
  // A page shows once the settings are in.
  await waitFor(() => control('gauges-show', 'switch'))
  return { backend, ...view }
}

const checked = (testId: string) => control(testId, 'radio').getAttribute('aria-checked')

describe('AltScreen page, gauges', () => {
  it('saves Show gauges, off until set', async () => {
    const { backend } = await altscreen({ 'altscreen.enabled': 'true' })
    const show = control('gauges-show', 'switch') as HTMLInputElement
    expect(show.checked).toBe(false)

    fireEvent.click(show)

    await waitFor(() => expect(backend.saved).toEqual([{ 'gps.gauges.show': 'true' }]))
  })

  it('holds the gauges settings while the AltScreen is off', async () => {
    await altscreen()
    expect(control('gauges-show', 'switch').closest('[inert]')).not.toBeNull()
    expect(control('gps-gauges-large', 'radio').closest('[inert]')).not.toBeNull()
    cleanup()

    await altscreen({ 'altscreen.enabled': 'true' })
    expect(control('gauges-show', 'switch').closest('[inert]')).toBeNull()
  })

  it('sets the size, large until set', async () => {
    const { backend } = await altscreen({ 'altscreen.enabled': 'true' })
    expect(checked('gps-gauges-large')).toBe('true')

    fireEvent.click(control('gps-gauges-small', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'gps.gauges': 'small' }]))
  })

  it('sets the style, German until set', async () => {
    const { backend } = await altscreen({ 'altscreen.enabled': 'true' })
    expect(checked('gauges-style-german')).toBe('true')

    fireEvent.click(control('gauges-style-italian', 'radio'))
    fireEvent.click(control('gauges-style-british', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'gps.gauges.style': 'italian' }, { 'gps.gauges.style': 'british' }]))
  })

  it('sets the speed units, km/h until set', async () => {
    const { backend } = await altscreen({ 'altscreen.enabled': 'true' })
    expect(checked('gauges-units-metric')).toBe('true')

    fireEvent.click(control('gauges-units-imperial', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'gps.units': 'imperial' }]))
  })

  it('sets the wheel mode, steering until set', async () => {
    const { backend } = await altscreen({ 'altscreen.enabled': 'true' })
    expect(checked('gauges-wheel-steering')).toBe('true')

    fireEvent.click(control('gauges-wheel-heading', 'radio'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'gps.wheel': 'heading' }]))
  })

  // Shift+F10 saves gps.gauges: the app bumps the settings version and the page re-reads the settings.
  it('reflects a gauges change made outside the page', async () => {
    const { backend, rerender } = await altscreen({ 'altscreen.enabled': 'true', 'gps.gauges': 'large' }, 1)
    expect(checked('gps-gauges-large')).toBe('true')

    backend.data = { ...backend.data, values: { ...backend.data.values, 'gps.gauges': 'small' } }
    rerender(<Shell state={appState({ ...live, settingsVersion: 2 })} backend={backend} />)

    await waitFor(() => expect(checked('gps-gauges-small')).toBe('true'))
  })
})
