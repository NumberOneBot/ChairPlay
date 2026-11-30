// The Keyboard page's part of the app's API (UiController.kt, AppUiApi.kt): the bindings, and learning an input from a joystick.
import type { SaveOutcome } from './api'

/** One action of input.properties, by its setting ("key.home"): its keys as the file names them, in order. */
export interface ActionKeys {
  keys: string[]
  defaults: string[]
  /** The keys it has whatever the file says: Escape for Back, Enter for Select. */
  fixed: string[]
}

/** The Keyboard page's data (GET /api/controls): the actions in the file's order, then the wheel and repeat. */
export interface ControlsData {
  actions: Record<string, ActionKeys>
  settings: Record<string, string>
  /** The joysticks plugged in now, by GUID: the names a `Joy <guid> …` input is shown by. */
  devices?: Record<string, string>
}

export interface InputBackend {
  /** The key bindings; null when the app has none to change. */
  keyBindings(): Promise<ControlsData | null>
  /** Saves input.properties changes; the actions a key moved from are among those saved. */
  saveKeyBindings(changes: Record<string, string>): Promise<SaveOutcome>
  /**
   * Waits for the next fresh press on any joystick (up to 30 s) and gives its name as input.properties writes it;
   * null when cancelled or when nothing came.
   */
  captureInput(): Promise<string | null>
  /** Ends a captureInput that waits. */
  cancelCapture(): Promise<void>
}
