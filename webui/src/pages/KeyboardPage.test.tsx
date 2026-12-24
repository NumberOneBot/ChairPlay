// The Input page's wait for an input: a key on the page, or the next joystick input from the app, whichever comes first.
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { absent, appState, control } from '../testing'

afterEach(cleanup)

async function inputPage(backend: FakeBackend) {
  const view = render(<Shell state={appState()} backend={backend} />)
  await waitFor(() => control('tab-keyboard', 'tab'))
  fireEvent.click(control('tab-keyboard', 'tab'))
  await screen.findByTestId('chip-key.home-0')
  return view
}

const pressAdd = (action: string) => fireEvent.click(control(`add-${action}`, 'button'))

describe('Input page', () => {
  it('saves a button from the app on the row', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    backend.captured('Pad Y')
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.siri': 'S, Pad Y' }]))
    await waitFor(() => expect(absent('input-wait')).toBe(true))
  })

  it('still takes a key pressed on the page', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd('key.siri')
    fireEvent.keyDown(window, { code: 'KeyX' })
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.siri': 'S, X' }]))
  })

  // Every mouse button but the left one, which clicks the page.
  it.each([
    [2, 'Mouse Right'],
    [1, 'Mouse Middle'],
    [3, 'Mouse Back'],
    [4, 'Mouse Forward'],
  ])('takes mouse button %s pressed on the page as %s', async (button, name) => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    fireEvent.mouseDown(window, { button })
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.siri': `S, ${name}` }]))
  })

  it('leaves the left mouse button to the page while it waits', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    fireEvent.mouseDown(window, { button: 0 })
    expect(backend.controlsSaved).toEqual([])
  })

  it('cancels the app wait with Esc and saves nothing', async () => {
    const backend = new FakeBackend()
    const cancel = vi.spyOn(backend, 'cancelCapture')
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    fireEvent.keyDown(window, { code: 'Escape' })
    await waitFor(() => expect(absent('input-wait')).toBe(true))
    expect(cancel).toHaveBeenCalled()
    expect(backend.controlsSaved).toEqual([])
  })

  it('ends the wait when the app finds no input', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    backend.captured(null)
    await waitFor(() => expect(absent('input-wait')).toBe(true))
    expect(backend.controlsSaved).toEqual([])
  })

  it('cancels the app wait when the page goes away', async () => {
    const backend = new FakeBackend()
    const cancel = vi.spyOn(backend, 'cancelCapture')
    const view = await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    view.unmount()
    expect(cancel).toHaveBeenCalled()
  })

  it('cancels the app wait when another row is clicked, and waits on that one', async () => {
    const backend = new FakeBackend()
    const cancel = vi.spyOn(backend, 'cancelCapture')
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    fireEvent.click(screen.getByTestId('chip-key.home-0'))
    await waitFor(() => expect(cancel).toHaveBeenCalled())
    await screen.findByTestId('input-wait')
    backend.captured('Pad X')
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.home': 'Pad X' }]))
  })

  it('asks for the next capture only after the last cancel has settled', async () => {
    const backend = new FakeBackend()
    backend.holdCancels = true
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    expect(backend.captureRequests).toBe(1)
    fireEvent.click(screen.getByTestId('chip-key.home-0'))
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(backend.captureRequests).toBe(1)
    backend.releaseCancels()
    await waitFor(() => expect(backend.captureRequests).toBe(2))
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(screen.getByTestId('input-wait')).toBeTruthy()
    backend.captured('Pad X')
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.home': 'Pad X' }]))
  })

  it('ends the wait and cancels the capture when the document hides', async () => {
    const backend = new FakeBackend()
    const cancel = vi.spyOn(backend, 'cancelCapture')
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    Object.defineProperty(document, 'hidden', { value: true, configurable: true })
    try {
      document.dispatchEvent(new Event('visibilitychange'))
      await waitFor(() => expect(absent('input-wait')).toBe(true))
      // The cancel follows the row's going, in its effect's cleanup.
      await waitFor(() => expect(cancel).toHaveBeenCalled())
    } finally {
      Object.defineProperty(document, 'hidden', { value: false, configurable: true })
    }
  })

  // A signed axis on Steering steers toward its side only, so a wheel resting in the middle is bound whole.
  const wheel = '030000006d04000072c2000000000000'
  it.each([
    ['key.steering', 'Pad RightX-', 'Pad LeftX, Pad RightX'],
    ['key.steering', `Joy ${wheel} Axis 0+ rest 0`, `Pad LeftX, Joy ${wheel} Axis 0 rest 0`],
    ['key.steering', `Joy ${wheel} Axis 2+ rest -1`, `Pad LeftX, Joy ${wheel} Axis 2+ rest -1`],
    ['key.siri', 'Pad LeftX+', 'S, Pad LeftX+'],
  ])('binds %s to %s as a whole axis only when it steers from the middle', async (action, captured, saved) => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd(action)
    await screen.findByTestId('input-wait')
    backend.captured(captured)
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ [action]: saved }]))
  })

  it('binds an axis whole to any action the app says is analog', async () => {
    const backend = new FakeBackend()
    backend.bindings!.actions['key.siri'].analog = true
    await inputPage(backend)
    pressAdd('key.siri')
    await screen.findByTestId('input-wait')
    backend.captured('Pad RightY-')
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.siri': 'S, Pad RightY' }]))
  })

  // The app refuses a key or button on Steering with input.properties' own words: the wait keeps it from being sent.
  it('keeps waiting on Steering through a key and a button, then saves the axis', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    pressAdd('key.steering')
    await screen.findByTestId('input-wait')
    fireEvent.keyDown(window, { code: 'KeyH' })
    await waitFor(() => expect(backend.captureRequests).toBe(2))
    backend.captured('Pad A')
    await waitFor(() => expect(backend.captureRequests).toBe(3))
    expect(screen.getByTestId('input-wait')).toBeTruthy()
    expect(backend.controlsSaved).toEqual([])
    backend.captured('Pad RightX-')
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.steering': 'Pad LeftX, Pad RightX' }]))
  })

  it('removes an input with the x on its chip, without starting a wait', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    fireEvent.click(screen.getByTestId('remove-key.knob.left-1'))
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.knob.left': 'Left' }]))
    expect(absent('input-wait')).toBe(true)
  })

  it('removes the focused input with Delete', async () => {
    const backend = new FakeBackend()
    await inputPage(backend)
    fireEvent.keyDown(control('chip-key.knob.left-0', 'button'), { key: 'Delete' })
    await waitFor(() => expect(backend.controlsSaved).toEqual([{ 'key.knob.left': 'Pad Left' }]))
  })

  it('gives a locked input no x', async () => {
    await inputPage(new FakeBackend())
    expect(absent('remove-key.media.next-0')).toBe(true)
    expect(screen.getByTestId('remove-key.media.next-1')).toBeTruthy()
  })

  it('takes five inputs on a row and no more', async () => {
    const backend = new FakeBackend()
    backend.bindings!.actions['key.siri'].keys = ['S', 'Pad A', 'Pad B', 'Pad X', 'Pad Y']
    await inputPage(backend)
    await screen.findByTestId('chip-key.siri-4')
    expect(absent('add-key.siri')).toBe(true)
    backend.bindings!.actions['key.home'].keys = ['Home']
    expect(control('add-key.home', 'button')).toBeTruthy()
  })
})
