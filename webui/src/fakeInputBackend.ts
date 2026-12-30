// The input part of the tests' backend (FakeBackend): the bindings it serves, input capture, and saving bindings.
import type { ControlsData, SaveOutcome } from './api'
import type { InputBackend } from './inputApi'
import { controlsData } from './testing'

export class FakeInputBackend implements InputBackend {
  bindings: ControlsData | null = controlsData()
  controlsSaved: Record<string, string>[] = []
  nextControlsOutcome: SaveOutcome | null = null

  /** The profile each save named; undefined for the one in force. */
  savedProfiles: (string | undefined)[] = []

  /** Another [profile]'s bindings are read only while an app holds one. */
  async keyBindings(profile?: string) {
    if (!this.bindings) return null
    const data = structuredClone(this.bindings)
    return profile && data.held?.length ? { ...data, profile } : data
  }

  /** Waiting captureInput calls; a test resolves one with `captured('Pad A')`, or null as a cancel or timeout does. */
  private captures: ((name: string | null) => void)[] = []
  /** How many captureInput calls the page has made. */
  captureRequests = 0
  async captureInput(): Promise<string | null> {
    this.captureRequests++
    return new Promise((resolve) => this.captures.push(resolve))
  }
  /** While set, cancelCapture stays pending until releaseCancels: the app serves requests on a thread pool. */
  holdCancels = false
  private releases: (() => void)[] = []
  async cancelCapture() {
    if (this.holdCancels) await new Promise<void>((resolve) => this.releases.push(resolve))
    this.captured(null)
  }
  releaseCancels() {
    this.releases.splice(0).forEach((release) => release())
  }
  captured(name: string | null) {
    this.captures.splice(0).forEach((resolve) => resolve(name))
  }

  /** Saves as the app does: a key taken from another action leaves it. */
  async saveKeyBindings(changes: Record<string, string>, profile?: string): Promise<SaveOutcome> {
    this.controlsSaved.push(changes)
    this.savedProfiles.push(profile)
    const outcome = this.nextControlsOutcome
    this.nextControlsOutcome = null
    if (outcome) return outcome
    const data = this.bindings!
    const applies: Record<string, 'now'> = {}
    for (const [key, value] of Object.entries(changes)) {
      applies[key] = 'now'
      if (!data.actions[key]) {
        data.settings[key] = value
        continue
      }
      const keys = value
        .split(',')
        .map((name) => name.trim())
        .filter(Boolean)
      data.actions[key].keys = keys
      for (const [other, action] of Object.entries(data.actions)) {
        if (other === key || !action.keys.some((name) => keys.includes(name))) continue
        action.keys = action.keys.filter((name) => !keys.includes(name))
        applies[other] = 'now'
      }
    }
    return { ok: true, applies }
  }
}
