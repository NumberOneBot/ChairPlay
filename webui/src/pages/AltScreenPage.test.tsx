import { cleanup, fireEvent, render, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { absent, appState, control } from '../testing'
import { FakeBackend } from '../fakeBackend'

afterEach(cleanup)

/** The shell on the AltScreen page, once the settings are in. */
async function altscreen(backend = new FakeBackend(), state = appState({ phase: 'active', canShowCarPlay: true })) {
  render(<Shell state={state} backend={backend} />)
  await waitFor(() => control('tab-altscreen', 'tab'))
  fireEvent.click(control('tab-altscreen', 'tab'))
  // A page shows once the settings are in.
  await waitFor(() => control('altscreen-enabled', 'switch'))
  return backend
}

/** A live session with the AltScreen on Map + card, the one view with a turn card to place. */
function onMapCard() {
  const state = appState({ phase: 'active', canShowCarPlay: true })
  return { ...state, controls: { ...state.controls!, altscreen: 'map-card' as const } }
}

const textbox = (testId: string) => control(testId, 'textbox') as HTMLInputElement
const radio = (group: string, value: string) => control(`${group}-${value}`, 'radio') as HTMLButtonElement
/** The values of the group's choices that are lit; [values] are all its choices. */
const chosen = (group: string, values: string[]) =>
  values.filter((value) => radio(group, value).getAttribute('aria-checked') === 'true')

const SIZES = ['1280x480', '1440x540', '1600x600', '1920x720']
const VIEWS = ['hud', 'map', 'map-card', 'card']
const AREAS = ['full', 'preset', 'custom']
const EDGES = ['top', 'bottom', 'left', 'right']

describe('AltScreen page', () => {
  it('turns the AltScreen on', async () => {
    const backend = await altscreen()
    const enabled = control('altscreen-enabled', 'switch') as HTMLInputElement
    expect(enabled.checked).toBe(false)

    fireEvent.click(enabled)

    await waitFor(() => expect(backend.saved).toEqual([{ 'altscreen.enabled': 'true' }]))
  })

  // Off, the AltScreen has nothing to set: everything but Enabled waits for it.
  it('holds every other setting while the AltScreen is off', async () => {
    await altscreen()
    const held = radio('altscreen-size', '1440x540').closest('[inert]') as HTMLElement

    expect(held).not.toBeNull()
    expect(held.contains(radio('altscreen-area', 'full'))).toBe(true)
    expect(held.contains(control('altscreen-enabled', 'switch'))).toBe(false)
    cleanup()

    const backend = new FakeBackend()
    backend.data = { ...backend.data, values: { ...backend.data.values, 'altscreen.enabled': 'true' } }
    await altscreen(backend)
    expect(document.querySelector('[inert]')).toBeNull()
  })

  it('saves a preset as both numbers', async () => {
    const backend = await altscreen()
    expect(chosen('altscreen-size', SIZES)).toEqual(['1440x540'])

    fireEvent.click(radio('altscreen-size', '1920x720'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'altscreen.width': '1920', 'altscreen.height': '720' }]))
  })

  it('marks a refused size, with no preset chosen', async () => {
    const backend = new FakeBackend()
    backend.nextOutcome = { ok: false, errors: { 'altscreen.width': 'Enter an even number of pixels' } }
    await altscreen(backend)

    fireEvent.change(textbox('altscreen.width'), { target: { value: '1441' } })
    fireEvent.keyDown(textbox('altscreen.width'), { key: 'Enter' })

    await waitFor(() => expect(textbox('altscreen.width').getAttribute('aria-invalid')).toBe('true'))
    expect(chosen('altscreen-size', SIZES)).toEqual([])
  })

  // The AltScreen's window dragged to another size: Actual size brings it back to one screen pixel per picture pixel.
  it('offers Actual size while the AltScreen window differs from its picture', async () => {
    const altscreenWindow = {
      width: 1200,
      height: 450,
      pictureWidth: 1440,
      pictureHeight: 540,
      minWidth: 0,
      minHeight: 0,
    }
    const backend = await altscreen(
      new FakeBackend(),
      appState({ phase: 'active', canShowCarPlay: true, altscreenWindow }),
    )

    fireEvent.click(control('altscreen-actual-size', 'button'))

    expect(backend.actualSized).toEqual(['altscreen'])
  })

  // The saved insets drawn on the AltScreen for a moment: a dotted green frame round what stays clear.
  it('shows the safe area on the AltScreen window, which it needs', async () => {
    const altscreenWindow = {
      width: 1440,
      height: 540,
      pictureWidth: 1440,
      pictureHeight: 540,
      minWidth: 0,
      minHeight: 0,
    }
    const backend = await altscreen(
      new FakeBackend(),
      appState({ phase: 'active', canShowCarPlay: true, altscreenWindow }),
    )

    fireEvent.click(control('altscreen-show-frame', 'button'))

    expect(backend.viewFrames).toEqual(['map'])
    cleanup()
    await altscreen()
    expect(absent('altscreen-show-frame')).toBe(true)
  })

  // The view as the controls window switches it: what the AltScreen shows now, changed at once.
  it('switches what the AltScreen shows, as the controls window does', async () => {
    const backend = await altscreen()
    expect(chosen('altscreen-view', VIEWS)).toEqual(['map'])

    fireEvent.click(radio('altscreen-view', 'map-card'))

    expect(backend.altscreens).toEqual(['map-card'])
    expect(backend.saved).toEqual([])
  })

  // Without a session there is no map to show: the group is off and shows nothing chosen.
  it('keeps the view off without a session', async () => {
    const backend = await altscreen(new FakeBackend(), appState({ phase: 'calling', canShowCarPlay: false }))

    expect(chosen('altscreen-view', VIEWS)).toEqual([])
    fireEvent.click(radio('altscreen-view', 'hud'))
    expect(backend.altscreens).toEqual([])
  })

  // The turn card's place means nothing but on Map + card: over the map, the turn card alone, or the HUD, it is not
  // there at all. Without a session, the view the AltScreen opens on decides.
  it("offers the turn card's place on Map + card alone", async () => {
    const state = appState({ phase: 'active', canShowCarPlay: true })
    for (const view of ['card', 'hud', 'map'] as const) {
      await altscreen(new FakeBackend(), { ...state, controls: { ...state.controls!, altscreen: view } })
      expect(absent('altscreen-cards-auto')).toBe(true)
      cleanup()
    }
    await altscreen(new FakeBackend(), { ...state, controls: { ...state.controls!, altscreen: 'map-card' } })
    expect(absent('altscreen-cards-auto')).toBe(false)
    cleanup()

    const saved = new FakeBackend()
    saved.data = { ...saved.data, values: { ...saved.data.values, 'altscreen.content': 'map-card' } }
    const waiting = appState({ phase: 'calling', canShowCarPlay: false })
    await altscreen(saved, { ...waiting, controls: { ...waiting.controls!, altscreen: null } })
    expect(absent('altscreen-cards-auto')).toBe(false)
  })

  it('keeps the map stream under the HUD when asked, off until set', async () => {
    const backend = await altscreen()
    const keep = control('altscreen-keep-map', 'switch') as HTMLInputElement
    expect(keep.checked).toBe(false)

    fireEvent.click(keep)

    await waitFor(() => expect(backend.saved).toEqual([{ 'altscreen.hud.stream': 'true' }]))
  })

  it('saves where the turn card starts, Auto until set', async () => {
    const backend = await altscreen(new FakeBackend(), onMapCard())
    expect(chosen('altscreen-cards', ['auto', 'left', 'right', 'top'])).toEqual(['auto'])

    fireEvent.click(radio('altscreen-cards', 'top'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'altscreen.cards': 'top' }]))
  })

  // The margins are the view's the AltScreen shows, inside its part of the frame: Map's here.
  it('saves the safe area of the view shown', async () => {
    const backend = await altscreen()
    fireEvent.change(textbox('altscreen.map.safe.bottom'), { target: { value: '60' } })
    fireEvent.blur(textbox('altscreen.map.safe.bottom'))

    await waitFor(() => expect(backend.saved).toEqual([{ 'altscreen.map.safe.bottom': '60' }]))
  })

  // The view shown has its own part of the frame, and its own margins inside that part.
  it('sets the part of the frame and the margins of the view shown', async () => {
    const backend = new FakeBackend()
    backend.data = { ...backend.data, values: { ...backend.data.values, 'altscreen.card.area': 'right5' } }
    const state = appState({ phase: 'active', canShowCarPlay: true })
    await altscreen(backend, { ...state, controls: { ...state.controls!, altscreen: 'card' } })

    expect(chosen('altscreen-area', AREAS)).toEqual(['preset'])
    expect(radio('altscreen-area-preset', 'right5').getAttribute('aria-checked')).toBe('true')
    fireEvent.click(radio('altscreen-area-preset', 'center3'))
    fireEvent.change(textbox('altscreen.card.safe.top'), { target: { value: '10' } })
    fireEvent.blur(textbox('altscreen.card.safe.top'))

    await waitFor(() =>
      expect(backend.saved).toEqual([{ 'altscreen.card.area': 'center3' }, { 'altscreen.card.safe.top': '10' }]),
    )
  })

  // The HUD is ChairPlay's own, on the whole window: neither a part of the frame nor margins to set.
  it('sets neither part nor margins for the HUD', async () => {
    const backend = new FakeBackend()
    const altscreenWindow = {
      width: 1440,
      height: 540,
      pictureWidth: 1440,
      pictureHeight: 540,
      minWidth: 0,
      minHeight: 0,
    }
    const state = appState({ phase: 'active', canShowCarPlay: true, altscreenWindow })
    await altscreen(backend, { ...state, controls: { ...state.controls!, altscreen: 'hud' } })

    expect(chosen('altscreen-area', AREAS)).toEqual([])
    expect(AREAS.every((value) => radio('altscreen-area', value).disabled)).toBe(true)
    expect(EDGES.every((edge) => textbox(`altscreen.safe.${edge}`).disabled)).toBe(true)
    expect(absent('altscreen-show-frame')).toBe(true)
  })
})
