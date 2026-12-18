import { t } from '../i18n/texts'

/**
 * The Input page's actions by group, in the page's order: each setting, the name the page gives it, and its tooltip.
 * Made as the page renders, after the state named the system the texts are for.
 */
export const keyGroups = (): [group: string, actions: [key: string, label: string, title?: string][], note?: string][] => [
  // A game's, through ChairPlay Bridge: first, and only in a profile that binds Cursor (owner, 2026-12-12)
  [
    CURSOR_GROUP,
    [
      ['key.cursor', 'Cursor', 'Turn the cursor over CarPlay on or off'],
      ['key.cursor.tap', 'Screen tap', 'Tap CarPlay under the cursor; hold and move to drag'],
      ['key.cursor.move', 'Move', 'The stick that moves the cursor'],
    ],
    'A cursor that another app shows over CarPlay',
  ],
  [
    'CarPlay',
    [
      ['key.knob.left', 'Left', 'Tilt the knob left to move the focus left'],
      ['key.knob.right', 'Right', 'Tilt the knob right'],
      ['key.knob.up', 'Up', 'Tilt the knob up'],
      ['key.knob.down', 'Down', 'Tilt the knob down'],
      ['key.knob.next', 'Turn forward', 'Turn the knob one step forward'],
      ['key.knob.previous', 'Turn back', 'Turn the knob one step back'],
      ['key.select', 'Select', 'Press the knob'],
      ['key.back', 'Back'],
      ['key.home', 'Home', 'CarPlay home screen'],
      ['key.siri', 'Siri'],
      ['key.maps', 'Maps', "Open CarPlay's navigation app, as a car's NAV key"],
      ['key.media.screen', 'Media', "Open CarPlay's Now Playing, as a car's MEDIA key"],
      ['key.phone', 'Phone', "Open CarPlay's Phone app, as a car's PHONE key"],
    ],
  ],
  [
    'Media and calls',
    [
      ['key.media.previous', 'Previous track'],
      ['key.media.playpause', 'Play or pause'],
      ['key.media.next', 'Next track'],
      ['key.volume.up', 'Volume up', t('keys.volumeUp')],
      ['key.volume.down', 'Volume down'],
      ['key.volume.mute', 'Mute'],
      ['key.call.answer', 'Answer call'],
      ['key.call.end', 'End call'],
    ],
  ],
  [
    'AltScreen',
    [
      ['key.altscreen.content', 'HUD or map', 'Switch the AltScreen between the HUD and the map view picked last'],
      ['key.altscreen.cards', 'Move cards', 'Auto, left, right, top'],
      ['key.altscreen.zoom.in', 'Zoom in', 'Zoom the AltScreen map in'],
      ['key.altscreen.zoom.out', 'Zoom out', 'Zoom the AltScreen map out'],
      ['key.gauges.show', 'Gauges', 'Show or hide the gauges on the AltScreen'],
      ['key.gauges', 'Gauge size', 'Switch the gauges between large and small'],
    ],
  ],
  [
    'ChairPlay',
    [
      ['key.settings', 'Settings', 'Open the settings, or go back from them'],
      ['key.altscreen.window', 'AltScreen window', 'Show or hide the AltScreen window, while the AltScreen is on'],
      ['key.controls', 'Controls window', 'Show or hide the controls window'],
      ['key.reconnect', 'Reconnect', 'End the CarPlay session gracefully and connect again'],
      ['key.screenshot', 'Screenshot', 'Save the CarPlay screen as a PNG file in the screenshots folder'],
      ['key.fullscreen', 'Full screen', 'Toggle full screen for the focused CarPlay or AltScreen window'],
      ['key.drive', 'Drive mode', 'Drive the GPS car with the drive mode controls, until pressed again'],
      ['key.brightness.up', 'Brightness up', "Make CarPlay on a game's screens brighter"],
      ['key.brightness.down', 'Brightness down', "Make CarPlay on a game's screens darker"],
      // ChairPlay's own, not the iPhone's (owner, 2026-12-13): with the game's screens' brightness.
      ['key.car.screen', 'Car screen', "Switch a game's car display between CarPlay and the car's own screen"],
      ['key.head', 'Binaural 3D', "Turn Binaural 3D on or off: the music from the cab's speakers as you turn your head"],
    ],
  ],
  [
    'Drive mode',
    [
      ['key.throttle', 'Throttle'],
      ['key.brake', 'Brake'],
      ['key.steer.left', 'Steer left'],
      ['key.steer.right', 'Steer right'],
      ['key.steering', 'Steering', 'An axis that steers the GPS car'],
    ],
    'Replace the bindings above while drive mode is on',
  ],
]

/** The group of a game's cockpit cursor, shown only in a profile that binds Cursor. */
export const CURSOR_GROUP = 'Cockpit cursor'
