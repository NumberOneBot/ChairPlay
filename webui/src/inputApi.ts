// The Keyboard page's part of the app's API (UiController.kt, AppUiApi.kt): the bindings, and learning an input from a joystick.
import type { SaveOutcome } from './api'

/** One action of input.properties, by its setting ("key.home"): its keys as the file names them, in order. */
export interface ActionKeys {
  keys: string[]
  defaults: string[]
  /** The keys it has whatever the file says: the keyboard's track keys for theirs. */
  fixed: string[]
  /** Why its fixed keys stay its own; absent for an action without any. */
  fixedReason?: string
  /** It takes only an axis, bound whole (ControlAction.analog). */
  analog: boolean
}

/** The Keyboard page's data (GET /api/controls): the actions in the file's order, then the wheel and repeat. */
export interface ControlsData {
  actions: Record<string, ActionKeys>
  settings: Record<string, string>
  /** The joysticks plugged in now, by GUID: the names a `Joy <guid> …` input is shown by. */
  devices?: Record<string, string>
  /** The input profiles, Default first, and the one whose bindings these are. */
  profiles?: string[]
  profile?: string
  /** The profiles another app holds, the one whose bindings win first; empty while no app holds any. */
  held?: string[]
}

export interface InputBackend {
  /** The key bindings in force, or [profile]'s while another app holds one; null when the app has none to change. */
  keyBindings(profile?: string): Promise<ControlsData | null>
  /**
   * Saves input.properties changes, the keys to [profile] or else to the one in force.
   * The actions a key moved from are among those saved.
   */
  saveKeyBindings(changes: Record<string, string>, profile?: string): Promise<SaveOutcome>
  /**
   * Waits for the next fresh press on any joystick (up to 30 s) and gives its name as input.properties writes it;
   * null when cancelled or when nothing came.
   */
  captureInput(): Promise<string | null>
  /** Ends a captureInput that waits. */
  cancelCapture(): Promise<void>
}
