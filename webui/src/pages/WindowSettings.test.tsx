import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { FakeBackend } from '../fakeBackend'
import { Shell } from '../shell/Shell'
import { appState, control } from '../testing'
import { ALL_FEATURES, setPlatform, WINDOWS } from '../i18n/platform'

afterEach(() => {
  cleanup()
  setPlatform(WINDOWS)
})

const MOVED = ['window.keep.aspect', 'window.always.on.top', 'window.title.signal', 'window.title.battery', 'window.iphone.notifications', 'window.front.on.call', 'window.front.on.notification',
  'window.flash.on.notification', 'window.tray', 'window.tray.on.close', 'altscreen.always.on.top', 'controls.always.on.top']

/** The shell on the page of tab [tab], once the settings are in. */
async function page(tab: string, backend: FakeBackend) {
  render(<Shell state={appState({ phase: 'active', canShowCarPlay: true })} backend={backend} />)
  fireEvent.click(control(`tab-${tab}`, 'tab'))
  // Each of these pages has a segmented group once the settings are in.
  await screen.findAllByRole('radiogroup')
}

describe('Windows', () => {
  it.each([
    ['app-carplay-on-top', 'window.always.on.top'],
    ['app-carplay-title-signal', 'window.title.signal'],
    ['app-carplay-title-battery', 'window.title.battery'],
    ['app-carplay-front-on-call', 'window.front.on.call'],
    ['app-carplay-front-on-notification', 'window.front.on.notification'],
    ['app-carplay-flash-on-notification', 'window.flash.on.notification'],
    ['app-altscreen-on-top', 'altscreen.always.on.top'],
    ['app-controls-on-top', 'controls.always.on.top'],
    ['app-tray', 'window.tray'],
  ])('%s saves only its own window preference without reconnecting', async (testId, key) => {
    const backend = new FakeBackend()
    await page('application', backend)
    const toggle = control(testId, 'switch') as HTMLInputElement
    expect(toggle.checked).toBe(false)

    fireEvent.click(toggle)
    await waitFor(() => expect(backend.saved).toEqual([{ [key]: 'true' }]))
    fireEvent.click(toggle)
    await waitFor(() => expect(backend.saved).toEqual([{ [key]: 'true' }, { [key]: 'false' }]))
    expect(backend.reconnects).toBe(0)
  })

  it('lets the CarPlay window keep its shape by default, and saves it off', async () => {
    const backend = new FakeBackend()
    await page('application', backend)
    const keep = control('app-carplay-keep-shape', 'switch') as HTMLInputElement
    expect(keep.checked).toBe(true)

    fireEvent.click(keep)
    await waitFor(() => expect(backend.saved).toEqual([{ 'window.keep.aspect': 'false' }]))
    expect(backend.reconnects).toBe(0)
  })

  // The tray's icon is the way back and out, so closing goes there only while the icon is kept.
  it('holds closing to the tray until minimizing to it is on, then saves it', async () => {
    const backend = new FakeBackend()
    await page('application', backend)
    const close = control('app-tray-on-close', 'switch') as HTMLInputElement
    expect(close.disabled).toBe(true)

    fireEvent.click(control('app-tray', 'switch'))
    await waitFor(() => expect(close.disabled).toBe(false))
    fireEvent.click(close)
    await waitFor(() => expect(backend.saved).toEqual([{ 'window.tray': 'true' }, { 'window.tray.on.close': 'true' }]))
  })

  // On unless turned off; when off, no notification brings the window forward.
  it('shows the iPhone notifications by default, and off it holds what a notification does to the window', async () => {
    const backend = new FakeBackend()
    await page('application', backend)
    const show = control('app-iphone-notifications', 'switch') as HTMLInputElement
    expect(show.checked).toBe(true)
    expect(screen.queryByTestId('notifications-need-le')).toBeNull()

    fireEvent.click(show)
    await waitFor(() => expect(backend.saved).toEqual([{ 'window.iphone.notifications': 'false' }]))
    for (const id of ['app-carplay-front-on-notification', 'app-carplay-flash-on-notification']) {
      await waitFor(() => expect((control(id, 'switch') as HTMLInputElement).disabled).toBe(true))
    }
  })

  // The notifications come over Bluetooth LE: an iPhone paired before ChairPlay paired it sends none.
  it('holds what a notification does to the window while the iPhone needs pairing again', async () => {
    render(<Shell state={appState({ phase: 'active', canShowCarPlay: true, setup: { ...appState().setup, notifications: 'unpaired' } })}
      backend={new FakeBackend()} />)
    fireEvent.click(control('tab-application', 'tab'))
    await screen.findAllByRole('radiogroup')
    for (const id of ['app-carplay-front-on-notification', 'app-carplay-flash-on-notification']) {
      expect((control(id, 'switch') as HTMLInputElement).disabled).toBe(true)
    }
    // And says why they are held.
    control('notifications-need-le', 'status')
  })

  // Where the system has no notifications yet, their switches show held under the same notice.
  // The call's switch works.
  it('holds every notification switch where the system has neither the iPhone notifications nor its messages', async () => {
    setPlatform({ ...WINDOWS, features: ALL_FEATURES.filter((it) => it !== 'iphoneNotifications' && it !== 'iphoneMessages') })
    const backend = new FakeBackend()
    await page('application', backend)
    for (const id of ['app-iphone-notifications', 'app-carplay-front-on-notification', 'app-carplay-flash-on-notification']) {
      expect((control(id, 'switch') as HTMLInputElement).disabled, id).toBe(true)
    }
    control('notifications-need-le', 'status')
    fireEvent.click(control('app-carplay-front-on-call', 'switch'))
    await waitFor(() => expect(backend.saved).toEqual([{ 'window.front.on.call': 'true' }]))
  })

  // The messages come over the plain pairing: with them alone the switches work, and nothing asks for Bluetooth LE.
  it('lets the notification switches work where the system has the iPhone messages alone', async () => {
    setPlatform({ ...WINDOWS, features: ALL_FEATURES.filter((it) => it !== 'iphoneNotifications') })
    const backend = new FakeBackend()
    await page('application', backend)
    expect(screen.queryByTestId('notifications-need-le')).toBeNull()
    expect(screen.queryByTestId('messages-forbidden')).toBeNull()

    fireEvent.click(control('app-carplay-flash-on-notification', 'switch'))
    await waitFor(() => expect(backend.saved).toEqual([{ 'window.flash.on.notification': 'true' }]))
    fireEvent.click(control('app-iphone-notifications', 'switch'))
    await waitFor(() => expect(backend.saved).toContainEqual({ 'window.iphone.notifications': 'false' }))
  })

  // The iPhone's own switch for this PC is off until its user turns it on: the page says where.
  it('says so while the iPhone lets the PC at no messages', async () => {
    render(<Shell state={appState({ phase: 'active', canShowCarPlay: true, setup: { ...appState().setup, messages: 'forbidden' } })}
      backend={new FakeBackend()} />)
    fireEvent.click(control('tab-application', 'tab'))
    await screen.findAllByRole('radiogroup')

    control('messages-forbidden', 'status')
  })

  // The windows' switches live on Application alone: no switch left on CarPlay or AltScreen saves one of them.
  it.each(['carplay', 'altscreen'])('the %s page has no window switch left', async (tab) => {
    const backend = new FakeBackend()
    backend.data.values['altscreen.enabled'] = 'true'
    await page(tab, backend)

    const toggles = screen.queryAllByRole('switch')
    for (const toggle of toggles) fireEvent.click(toggle)

    // Each switch saves its own key: once every click is saved, none of them is a window's.
    await waitFor(() => expect(backend.saved).toHaveLength(toggles.length))
    expect(backend.saved.flatMap(Object.keys).filter((key) => MOVED.includes(key))).toEqual([])
  })
})
