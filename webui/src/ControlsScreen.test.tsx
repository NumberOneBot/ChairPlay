import { cleanup, fireEvent, render } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { ControlsScreen } from './ControlsScreen'
import { absent, appState, control } from './testing'
import { FakeBackend } from './fakeBackend'

afterEach(cleanup)

const live = { canShowCarPlay: true }

describe('ControlsScreen', () => {
  // A button holds its control while it is held, as a key does, so CarPlay can tell a long press.
  it('presses a button on the pointer going down and releases it on the pointer going up', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState(live)} backend={backend} />)

    const back = control('control-back', 'button')
    fireEvent.pointerDown(back)
    fireEvent.pointerUp(back)
    fireEvent.pointerDown(control('control-media.next', 'button'))
    fireEvent.pointerCancel(control('control-media.next', 'button'))

    expect(backend.controls).toEqual(['back down', 'back up', 'media.next down', 'media.next up'])
  })

  // The wheel over the knob turns it, a step a notch, down moving the focus forward as the main window's wheel does.
  it('turns the knob with the wheel', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState(live)} backend={backend} />)

    const knob = control('knob', 'group')
    fireEvent.wheel(knob, { deltaY: 100 })
    fireEvent.wheel(knob, { deltaY: -100 })

    expect(backend.controls).toEqual(['knob.next down', 'knob.next up', 'knob.previous down', 'knob.previous up'])
  })

  it('disables the zoom while there is no AltScreen to work', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState({ canShowCarPlay: false })} backend={backend} />)

    const zoom = control('control-altscreen.zoom.in', 'button') as HTMLButtonElement
    expect(zoom.disabled).toBe(true)
    expect((control('control-altscreen.zoom.out', 'button') as HTMLButtonElement).disabled).toBe(true)
    fireEvent.pointerDown(zoom)

    expect(backend.controls).toEqual([])
  })

  // A hidden AltScreen shows nothing to zoom: the zoom waits for the window to be on screen.
  it('disables the zoom while the AltScreen is hidden', () => {
    const windows = { altscreen: { available: true, visible: false }, controls: { available: true, visible: true } }
    render(<ControlsScreen state={appState({ ...live, windows })} backend={new FakeBackend()} />)

    expect((control('control-altscreen.zoom.in', 'button') as HTMLButtonElement).disabled).toBe(true)
  })

  // Only a map zooms: Map and Map + card; the HUD and the turn card leave the zoom disabled.
  it('zooms only a map', () => {
    for (const [view, zooms] of [
      ['map', true],
      ['map-card', true],
      ['hud', false],
      ['card', false],
    ] as const) {
      const state = appState(live)
      const { unmount } = render(
        <ControlsScreen
          state={{ ...state, controls: { ...state.controls!, altscreen: view } }}
          backend={new FakeBackend()}
        />,
      )
      expect((control('control-altscreen.zoom.in', 'button') as HTMLButtonElement).disabled).toBe(!zooms)
      unmount()
    }
  })

  // Windows shows access keys while Alt is held; the buttons show theirs the same way.
  it('shows each button its key while Alt is held', () => {
    const state = appState(live)
    const { rerender } = render(<ControlsScreen state={state} backend={new FakeBackend()} />)
    expect(absent('control-back-key')).toBe(true)

    rerender(
      <ControlsScreen
        state={{ ...state, controls: { ...state.controls!, altHeld: true } }}
        backend={new FakeBackend()}
      />,
    )

    expect(absent('control-back-key')).toBe(false)
  })

  // A click on a button gives the page the keyboard; every key of the app still works, as pressed on the window.
  it('hands every key on to the app', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState(live)} backend={backend} />)

    fireEvent.keyDown(window, { code: 'ArrowUp', key: 'ArrowUp' })
    fireEvent.keyUp(window, { code: 'ArrowUp', key: 'ArrowUp' })

    expect(backend.keys).toEqual(['Up press everything', 'Up release everything'])
  })

  // Num Enter is a key of its own, free by default (owner, 2026-12-11).
  it('hands Num Enter on as Num Enter', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState(live)} backend={backend} />)

    fireEvent.keyDown(window, { code: 'NumpadEnter', key: 'Enter' })

    expect(backend.keys).toEqual(['KP_Enter press everything'])
  })

  // Tab turns the knob; it must not also move a focus ring over the buttons, nor Enter or Space press one.
  it('keeps the keys it hands on from moving about the page', () => {
    const backend = new FakeBackend()
    render(<ControlsScreen state={appState(live)} backend={backend} />)

    expect(fireEvent.keyDown(window, { code: 'Tab', key: 'Tab' })).toBe(false)
    expect(fireEvent.keyDown(window, { code: 'Enter', key: 'Enter' })).toBe(false)
    expect(backend.keys).toEqual(['Tab press everything', 'Enter press everything'])
  })

  // The Keyboard page's Show keys on the buttons.
  it('shows each button its key always when the settings say so', () => {
    render(<ControlsScreen state={appState({ ...live, controlsKeys: true })} backend={new FakeBackend()} />)

    expect(absent('control-back-key')).toBe(false)
  })

  it('shows the keys while Alt is held over the page itself', () => {
    render(<ControlsScreen state={appState(live)} backend={new FakeBackend()} />)

    fireEvent.keyDown(window, { key: 'Alt' })
    expect(absent('control-back-key')).toBe(false)
    fireEvent.keyUp(window, { key: 'Alt' })
    expect(absent('control-back-key')).toBe(true)
  })

  it('shows the mute button pressed while ChairPlay is muted', () => {
    const state = appState(live)
    const { rerender } = render(<ControlsScreen state={state} backend={new FakeBackend()} />)
    expect(control('control-volume.mute', 'button').getAttribute('aria-pressed')).toBe('false')

    rerender(
      <ControlsScreen
        state={{ ...state, controls: { ...state.controls!, volume: { level: 60, muted: true } } }}
        backend={new FakeBackend()}
      />,
    )

    expect(control('control-volume.mute', 'button').getAttribute('aria-pressed')).toBe('true')
  })

  // The Siri key lights while Siri listens (owner, 2026-12-19).
  it('marks the Siri key while Siri listens', () => {
    const state = appState(live)
    const { rerender } = render(<ControlsScreen state={state} backend={new FakeBackend()} />)
    expect(control('control-siri', 'button').hasAttribute('data-listening')).toBe(false)

    rerender(
      <ControlsScreen state={{ ...state, controls: { ...state.controls!, voiceListening: true } }} backend={new FakeBackend()} />,
    )

    expect(control('control-siri', 'button').hasAttribute('data-listening')).toBe(true)
  })
})
