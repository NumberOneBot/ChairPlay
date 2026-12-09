// The game's car display as the app reports it (UiGameDisplay.kt): what a game tells ChairPlay about the screen it
// shows CarPlay on.

export interface GameDisplay {
  width: number
  height: number
  widthMm: number
  heightMm: number
  /** Its driving side and dock (display.dock's words), null from an older record. */
  rightHandDrive: boolean | null
  dock: 'auto' | 'driver' | 'bottom' | null
  /** True when the car's CarPlay has rounded corners, over display.corners; null or absent: the game says nothing of them. */
  roundedCorners?: boolean | null
  /** The game still gives it: the page's display fields are off; once it is gone they open, a value saved drops it. */
  held: boolean
}

export interface DisplayState {
  /** A game's car display, over the display settings until the app restarts; null without one. */
  gameDisplay: GameDisplay | null
}
