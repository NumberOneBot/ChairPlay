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
]

// Shown both as the Decoding row's tooltip and as the hint line under the video rows.
const DECODING_FALLBACK =
  'Hardware decoding automatically falls back to software if the GPU is unavailable or decoding fails'

/** The picture CarPlay draws: its size and frame rate, how large it is, its look, and the safe area. */
export function CarPlayPage({ state, backend, settings }: { state: AppState; backend: Backend; settings: Settings }) {
  const pending = pendingOf(state)
  const { field, choice, note } = parts(settings, pending)
  const displayFallback = settings.data?.display ?? { width: 1280, height: 720 }
  const game = state.gameDisplay ?? undefined
  // While a game still sends its display, its fields are off; they open once the game is gone.
  const gameHolds = game?.held ?? false
  const gameHoldsTip = gameHolds
    ? 'Another app controls this through telemetry. Close that app to set your own.'
    : undefined
  // The game's dock and side apply only while this page's dock is auto; then the side is the game's.
  // The game's rounded corners replace the file's while it sends them; a game that says nothing leaves the file's.
  const cornersFromGame = gameHolds && game?.roundedCorners === true
  const rateFromGame = gameHolds && !!game?.fps
  const touchFromGame = gameHolds && !!game?.touch
  const sideFromGame =
    gameHolds && !!game?.dock && game.rightHandDrive !== null && (settings.value('display.dock') || 'auto') === 'auto'
  return (
    <>
      {/* One notice for the page, saying what each held control's tooltip says. */}
      {gameHolds && (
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
        gameSize={game}
        gameHolds={gameHolds}
        title={gameHoldsTip}
      />
      <Row
        label="Physical size"
        title={gameHoldsTip ?? 'Leave blank for 200 mm wide, with the height from the aspect ratio'}
      >
        {field('display.physical.width.mm', 'Physical width', '200', {
          className: 'short c',
          shown: game && String(game.widthMm),
          disabled: gameHolds,
        })}
        <span className="x times">×</span>
        {field('display.physical.height.mm', 'Physical height', 'auto', {
          className: 'short c',
          shown: game && String(game.heightMm),
          disabled: gameHolds,
        })}
        <span className="unit">mm</span>
        <span className="x">or</span>
        {field('display.ppi', 'Pixels per inch', 'auto', { className: 'short c', shown: game && '', disabled: gameHolds })}
        <span className="unit">ppi</span>
        <Changed keys={['display.physical.width.mm', 'display.physical.height.mm', 'display.ppi']} pending={pending} />
      </Row>
      <Row label="Frame rate" title={rateFromGame ? gameHoldsTip : undefined}>
        {choice(
          'display.fps',
          'Frame rate',
          '60',
          [
            ['30', '30'],
            ['60', '60'],
          ],
          { className: 'half', unit: 'fps', shown: game?.fps ? String(game.fps) : undefined, disabled: rateFromGame },
        )}
      </Row>
      <Row label="Video codec" title="Codecs offered to the iPhone for both screens">
        {choice('video.codecs', 'Video codec', 'h264', [
          ['h264', 'H264'],
          ['h264+h265', 'H265'],
        ])}
      </Row>
      <Row label="Decoding" title={DECODING_FALLBACK}>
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
        <span className="hint">{DECODING_FALLBACK}</span>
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
        title={touchFromGame ? gameHoldsTip : 'The touchscreen CarPlay is told of: with one, CarPlay shows scroll buttons in its lists'}
      >
        {choice('display.touch', 'Touchscreen', 'swipe', [
          [
            'swipe',
            'Swipe',
            'A touchscreen that swipes: CarPlay shows scroll buttons, and lists also scroll by swiping',
          ],
          ['tap', 'Tap only', 'A touchscreen that only taps: CarPlay shows scroll buttons for its lists'],
          [
            'none',
            'None',
            'No touchscreen: CarPlay leaves out its scroll buttons; the mouse still taps, but some apps ignore swipes',
          ],
        ], { shown: game?.touch ?? undefined, disabled: touchFromGame })}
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
          { shown: sideFromGame ? String(game?.rightHandDrive) : undefined, disabled: sideFromGame },
        )}
      </Row>
      <Row
        label="Outside safe area"
        title={gameHoldsTip ?? 'What CarPlay draws outside the safe area (drawUIOutsideSafeArea)'}
      >
        {choice('display.safe.draw.outside', 'Outside safe area', 'true', [
          ['false', 'Black'],
          ['true', 'Wallpaper'],
        ], { shown: gameHolds ? String(game?.drawOutsideSafe) : undefined, disabled: gameHolds })}
      </Row>
      <Row label="Corners" title={cornersFromGame ? gameHoldsTip : undefined}>
        {choice(
          'display.corners',
          'Corners',
          'square',
          [
            ['square', 'Square'],
            ['rounded', 'Rounded'],
          ],
          { shown: cornersFromGame ? 'rounded' : undefined, disabled: cornersFromGame },
        )}
      </Row>
      {/* What leaves CarPlay for the settings or a game's car screen: the button, and Back on the home screen. */}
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
      {/* When off, pressing Back on the home screen keeps you in CarPlay. */}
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
      <SafeArea
        settings={settings}
        prefix="display.safe"
        label="Insets"
        pending={pending}
        shown={gameHolds ? game?.safe : undefined}
        disabled={gameHolds}
        title={gameHoldsTip}
      />
    </>
  )
}
