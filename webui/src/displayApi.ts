// The car display a game reports: the in-game screen it shows CarPlay on (UiGameDisplay.kt).

export interface GameDisplay {
  width: number
  height: number
  widthMm: number
  heightMm: number
  /** Driving side and dock, in display.dock's values; null from an older record. */
  rightHandDrive: boolean | null
  dock: 'auto' | 'driver' | 'bottom' | null
  /** Whether the car's CarPlay has rounded corners, overriding display.corners; null or absent when the game doesn't say. */
  roundedCorners?: boolean | null
  /** CarPlay's safe area on it, px at each edge, overriding display.safe.*; all 0 without one. */
  safe: { top: number; left: number; right: number; bottom: number }
  /** Whether CarPlay draws its wallpaper outside that area, overriding display.safe.draw.outside; else black. */
  drawOutsideSafe: boolean
  /** Frames a second, overriding display.fps; null or absent when the game asks for none. */
  fps?: number | null
  /** What its touchscreen can do, overriding display.touch; null or absent when the game says nothing of it. */
  touch?: 'swipe' | 'tap' | 'none' | null
  /**
   * True while the game still sends it: the page's display fields are disabled.
   * Once the game is gone the fields open, and saving a value drops the game's display.
   */
  held: boolean
}

export interface DisplayState {
  /** A game's car display, which overrides the display settings until the app restarts; null without one. */
  gameDisplay: GameDisplay | null
}
