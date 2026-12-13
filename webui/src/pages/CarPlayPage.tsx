import type { AppState, Backend } from '../api'
import { Group, Message, Row, Switch } from '../shell/controls'
import type { Settings } from '../shell/useSettings'
import { ActualSize, Changed, parts, pendingOf, SafeArea, SizeRows } from './parts'

/** Common car and desktop display sizes, the 480 px tall ones first. */
const PRESETS = [
  [800, 480],
  [1024, 480],
  [1280, 480],
  [1280, 720],
  [1920, 720],
  [1080, 1080],
  [1920, 1080],
  [2560, 1080],
  [2560, 1440],
] as const

const DISPLAY_KEYS = [
  'display.width',
  'display.height',
  'display.fps',
  'video.codecs',
  'video.decoder',
  'display.physical.width.mm',
  'display.physical.height.mm',
  'display.ppi',
]
const LOOK_KEYS = [
  'display.theme',
  'display.dock',
  'display.right.hand.drive',
  'display.safe.draw.outside',
  'display.corners',
  'display.touch',
  'car.button',
  'car.button.back',
]

/** The picture CarPlay draws: its size and frame rate, how large it is, its look, and the safe area. */
export function CarPlayPage({ state, backend, settings }: { state: AppState; backend: Backend; settings: Settings }) {
  const pending = pendingOf(state)
  const { field, choice, note } = parts(settings, pending)
  const displayFallback = settings.data?.display ?? { width: 1280, height: 720 }
  const game = state.gameDisplay ?? undefined
  // While the game still gives its display, its fields are off (owner, 2026-12-08): the game gone, they open.
  const off = game?.held ?? false
  const held = off ? 'Another app controls this through telemetry. Close that app to set your own.' : undefined
  // The game's dock and side are in force only while this dock is auto (owner, 2026-12-08): then the side is the game's.
  // The game's rounded corners over the file's while it gives them; a game that says nothing of them leaves the file's.
  const cornersFromGame = off && game?.roundedCorners === true
  const sideFromGame = off && !!game?.dock && game.rightHandDrive !== null && (settings.value('display.dock') || 'auto') === 'auto'
  return (
    <>
      {/* The page says what the held controls' tooltips each say (owner, 2026-12-09). */}
      {off && (
        <Message tone="info" testId="game-holds-display" head="Another app controls some of these settings through telemetry."
          text="Close that app to set your own." />
      )}
      <Group title="Display" note={note(DISPLAY_KEYS)} />
      {/* Blank in the file: the size the app runs at, which is its default. */}
      <SizeRows
        settings={settings}
        prefix="display"
        presets={PRESETS}
        columns={3}
        fallback={displayFallback}
        after={<ActualSize sizes={state.mainWindow} window="main" backend={backend} />}
        pending={pending}
        held={game}
        off={off}
        title={held}
      />
      <Row label="Physical size" title={held ?? 'Leave blank for 200 mm wide, with the height from the aspect ratio'}>
        {field('display.physical.width.mm', 'Physical width', '200', 'short c', game && String(game.widthMm), off)}
        <span className="x times">×</span>
        {field('display.physical.height.mm', 'Physical height', 'auto', 'short c', game && String(game.heightMm), off)}
        <span className="unit">mm</span>
        <span className="x">or</span>
        {field('display.ppi', 'Pixels per inch', 'auto', 'short c', game && '', off)}
        <span className="unit">ppi</span>
        <Changed keys={['display.physical.width.mm', 'display.physical.height.mm', 'display.ppi']} pending={pending} />
      </Row>
      <Row label="Frame rate">
        {choice(
          'display.fps',
          'Frame rate',
          '60',
          [
            ['30', '30'],
            ['60', '60'],
          ],
          'half',
          'fps',
        )}
      </Row>
      <Row label="Video codec" title="Codecs offered to the iPhone for both screens">
        {choice('video.codecs', 'Video codec', 'h264', [
          ['h264', 'H264'],
          ['h264+h265', 'H265'],
        ])}
      </Row>
      <Row label="Decoding" title="Hardware decoding automatically falls back to software if the GPU is unavailable or decoding fails">
        {choice('video.decoder', 'Decoding', 'hardware', [
          ['hardware', 'Hardware', 'Use the GPU for both screens; fall back to software if unavailable or decoding fails'],
          ['software', 'Software', 'Decode both screens on the CPU'],
        ])}
      </Row>
      <Row className="hint-row">
        <span className="hint">
          With H265 selected, both codecs are offered and the iPhone chooses which to use
        </span>
      </Row>
      <Row className="hint-row">
        <span className="hint">
          Hardware decoding automatically falls back to software if the GPU is unavailable or decoding fails
        </span>
      </Row>
      <Group title="Appearance" note={note(LOOK_KEYS)} />
      <Row label="Theme">
        {choice('display.theme', 'Theme', 'system', [
          ['system', 'System'],
          ['phone', 'Phone'],
          ['light', 'Light'],
          ['dark', 'Dark'],
        ])}
      </Row>
      <Row
        label="Touchscreen"
        title="The touchscreen CarPlay is told of: with one, CarPlay shows scroll buttons in its lists"
      >
        {choice('display.touch', 'Touchscreen', 'none', [
          [
            'none',
            'None',
            'No touchscreen: CarPlay leaves out its scroll buttons; the mouse still taps and drags, the keys move the focus',
          ],
          [
            'swipe',
            'Swipe',
            'A touchscreen that swipes: CarPlay shows scroll buttons, and lists also scroll by swiping',
          ],
          ['tap', 'Tap only', 'A touchscreen that only taps: CarPlay shows scroll buttons for its lists'],
        ])}
      </Row>
      <Row label="Dock">
        {choice('display.dock', 'Dock', 'auto', [
          ['auto', 'Auto'],
          ['driver', 'Driver side'],
          ['bottom', 'Bottom'],
        ])}
      </Row>
      <Row
        label="Driver side"
        title={
          sideFromGame
            ? "The game sets the driver side through ChairPlay Bridge. Choose a dock other than Auto to set your own."
            : 'The side the driver sits on: CarPlay puts its dock and controls there'
        }
      >
        {choice(
          'display.right.hand.drive',
          'Driver side',
          'false',
          [
            ['false', 'Left'],
            ['true', 'Right'],
          ],
          undefined,
          undefined,
          sideFromGame,
        )}
      </Row>
      <Row label="Outside safe area" title="What CarPlay draws outside the safe area (drawUIOutsideSafeArea)">
        {choice('display.safe.draw.outside', 'Outside safe area', 'true', [
          ['false', 'Black'],
          ['true', 'Wallpaper'],
        ])}
      </Row>
      <Row label="Corners" title={cornersFromGame ? held : undefined}>
        {choice(
          'display.corners',
          'Corners',
          'square',
          [
            ['square', 'Square'],
            ['rounded', 'Rounded'],
          ],
          undefined,
          undefined,
          cornersFromGame,
        )}
      </Row>
      {/* What leaves CarPlay for the settings or a game's car screen: the button, and Back on the home screen (owner,
          2026-12-13). */}
      <Group title="Car button" note="Opens the settings or a game's car screen" />
      <Row label="Home screen" title="Show ChairPlay's button, the armchair, on the CarPlay home screen">
        {/* Blank in the file is on, as the app reads it. */}
        <Switch
          label="Show the car button"
          checked={settings.value('car.button') !== 'false'}
          onChange={(on) => settings.save({ 'car.button': String(on) })}
          testId="carplay-car-button"
        />
        <Changed keys={['car.button']} pending={pending} />
      </Row>
      {/* Off, Back pressed again and again past the home screen stays in CarPlay (owner, 2026-12-13). */}
      <Row
        title={
          settings.value('car.button') === 'false'
            ? 'Turn on Show the car button first'
            : 'Let Back on the CarPlay home screen leave CarPlay, as the car button does'
        }
      >
        <Switch
          label="Back button leaves CarPlay"
          checked={settings.value('car.button.back') === 'true'}
          disabled={settings.value('car.button') === 'false'}
          onChange={(on) => settings.save({ 'car.button.back': String(on) })}
          testId="carplay-car-back"
        />
      </Row>
      <Group title="Safe area" note="Pixels at each edge" />
      <SafeArea settings={settings} prefix="display.safe" label="Insets" pending={pending} />
    </>
  )
}
