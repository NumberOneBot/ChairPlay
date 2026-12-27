import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { Shell } from '../shell/Shell'
import { appState, control } from '../testing'
import { FakeBackend } from '../fakeBackend'

afterEach(cleanup)

/** The shell on the CarPlay page, once the settings are in; [values] over the fake backend's settings. */
async function carplay(state = appState({ phase: 'active', canShowCarPlay: true }), values: Record<string, string> = {}) {
  const backend = new FakeBackend()
  Object.assign(backend.data.values, values)
  render(<Shell state={state} backend={backend} />)
  await screen.findAllByRole('textbox')
  fireEvent.click(screen.getByTestId('tab-carplay'))
}

const NO_SAFE = { safe: { top: 0, left: 0, right: 0, bottom: 0 }, drawOutsideSafe: true }

const field = (key: string) => control(key, 'textbox') as HTMLInputElement
const presets = () =>
  ['1280x720', '1920x720', '800x480'].map((size) => control(`display-size-${size}`, 'radio').getAttribute('aria-checked'))

describe('CarPlay page, a game\'s car display', () => {
  it('shows the game\'s size and millimetres in the fields, held, with no preset chosen', async () => {
    await carplay(
      appState({
        phase: 'active',
        canShowCarPlay: true,
        gameDisplay: { ...NO_SAFE, width: 2160, height: 1182, widthMm: 355, heightMm: 194, rightHandDrive: null, dock: null, held: true },
      }),
    )

    expect([field('display.width').value, field('display.height').value]).toEqual(['2160', '1182'])
    expect([field('display.physical.width.mm').value, field('display.physical.height.mm').value]).toEqual(['355', '194'])
    for (const key of ['display.width', 'display.height', 'display.physical.width.mm', 'display.physical.height.mm', 'display.ppi']) {
      expect(field(key).disabled).toBe(true)
    }
    expect(presets()).toEqual(['false', 'false', 'false'])
  })

  const driving = (dock: 'driver' | 'bottom' | null, held = true) =>
    appState({
      phase: 'active',
      canShowCarPlay: true,
      gameDisplay: { ...NO_SAFE, width: 2160, height: 1182, widthMm: 355, heightMm: 194, rightHandDrive: true, dock, held },
    })

  // The page says the game holds some of its controls, not only each control's tooltip.
  it('says the game holds some settings while it gives its display, and no more once it is gone', async () => {
    await carplay(driving('driver'))
    expect(screen.queryByTestId('game-holds-display')).not.toBeNull()
    cleanup()
    await carplay(driving('driver', false))
    expect(screen.queryByTestId('game-holds-display')).toBeNull()
  })

  it("opens the fields once the game is gone, still showing the game's display, no preset chosen", async () => {
    await carplay(driving('driver', false))

    expect(field('display.width').value).toBe('2160')
    for (const key of ['display.width', 'display.physical.width.mm', 'display.ppi']) expect(field(key).disabled).toBe(false)
    expect(presets()).toEqual(['false', 'false', 'false'])
    expect(sides()).toEqual([false, false])
  })
  const sides = () => ['false', 'true'].map((side) => (control(`display.right.hand.drive-${side}`, 'radio') as HTMLButtonElement).disabled)

  it("holds the driver side while the game's dock is in force, its own dock auto", async () => {
    await carplay(driving('driver'))
    expect(sides()).toEqual([true, true])
  })

  it('leaves the driver side open with a dock of its own, or a game that gives none', async () => {
    await carplay(driving('bottom'), { 'display.dock': 'driver' })
    expect(sides()).toEqual([false, false])
    cleanup()
    await carplay(driving(null))
    expect(sides()).toEqual([false, false])
  })

  const corners = () =>
    ['square', 'rounded'].map((choice) => {
      const button = control(`display.corners-${choice}`, 'radio') as HTMLButtonElement
      return [button.disabled, button.getAttribute('aria-checked')]
    })

  it("holds the corners while the game asks for rounded ones, and leaves the file's when it says nothing", async () => {
    await carplay(
      appState({
        phase: 'active',
        canShowCarPlay: true,
        gameDisplay: {
          ...NO_SAFE, width: 1168, height: 560, widthMm: 223, heightMm: 107, rightHandDrive: false, dock: 'driver', roundedCorners: true, held: true,
        },
      }),
      { 'display.corners': 'square' },
    )
    expect(corners().map(([disabled]) => disabled)).toEqual([true, true])
    cleanup()
    await carplay(driving('driver'), { 'display.corners': 'square' })
    expect(corners()).toEqual([[false, 'true'], [false, 'false']])
  })

  const touches = () =>
    ['swipe', 'tap', 'none'].map((mode) => {
      const button = control(`display.touch-${mode}`, 'radio') as HTMLButtonElement
      return [button.disabled, button.getAttribute('aria-checked')]
    })

  it("holds the touchscreen while the game gives one, over the file's, and leaves it open when it says nothing", async () => {
    const giving = (touch: 'swipe' | null) => {
      const state = driving('driver')
      return { ...state, gameDisplay: { ...state.gameDisplay!, touch } }
    }
    await carplay(giving('swipe'), { 'display.touch': 'none' })
    expect(touches()).toEqual([[true, 'true'], [true, 'false'], [true, 'false']])
    cleanup()
    await carplay(giving(null), { 'display.touch': 'none' })
    expect(touches()).toEqual([[false, 'false'], [false, 'false'], [false, 'true']])
  })

  const rates = () =>
    ['30', '60'].map((rate) => {
      const button = control(`display.fps-${rate}`, 'radio') as HTMLButtonElement
      return [button.disabled, button.getAttribute('aria-checked')]
    })

  it('holds the frame rate while the game asks for one, and leaves it open when it asks for none', async () => {
    const asking = (fps: number | null, held: boolean) => {
      const state = driving('driver', held)
      return { ...state, gameDisplay: { ...state.gameDisplay!, fps } }
    }
    await carplay(asking(30, true))
    expect(rates()).toEqual([[true, 'true'], [true, 'false']])
    cleanup()
    await carplay(asking(30, false))
    expect(rates()).toEqual([[false, 'true'], [false, 'false']])
    cleanup()
    await carplay(asking(null, true))
    expect(rates()).toEqual([[false, 'false'], [false, 'true']])
  })

  it('shows the settings, open, without one', async () => {
    await carplay()

    expect(field('display.width').disabled).toBe(false)
    expect(field('display.physical.width.mm').disabled).toBe(false)
    expect(presets()[0]).toBe('true')
  })
})
