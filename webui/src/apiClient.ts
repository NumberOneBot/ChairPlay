// Client for the app's JSON API (UiServer.kt), at the address the page came from. Types are in api.ts.
import type {
  AltscreenContent,
  AppState,
  Backend,
  ControlsData,
  DemoKind,
  FolderSizes,
  KeyPhase,
  PictureWindow,
  SaveOutcome,
  Screen,
  SettingsData,
  WindowName,
  WindowsLocation,
  WindowsPlace,
} from './api'
import type { TrackAction } from './gps/trackApi'
import type { CommandOutcome, GpsMethod, SetupAction, SetupIntent, SetupStep } from './gpsApi'
import type { SupportAction } from './supportApi'

export class ApiError extends Error {}

/** No contact lost, the app gone (closed or restarting), or the app answering its state with an error. */
export type Lost = false | 'gone' | 'failing'

export class Api implements Backend {
  private async request(method: 'GET' | 'POST', path: string, body?: unknown): Promise<{ status: number; data: any }> {
    const response = await fetch(`/api/${path}`, {
      method,
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    const data = await response.json().catch(() => ({}))
    return { status: response.status, data }
  }

  async state(): Promise<AppState> {
    const { status, data } = await this.request('GET', 'state')
    if (status !== 200) throw new ApiError(data.error ?? `state failed (${status})`)
    return data as AppState
  }

  async settings(): Promise<SettingsData> {
    return (await this.request('GET', 'settings')).data as SettingsData
  }

  async save(changes: Record<string, string>): Promise<SaveOutcome> {
    return this.saveTo('settings', changes)
  }

  async folderSizes(): Promise<FolderSizes> {
    return (await this.request('GET', 'folder-sizes')).data as FolderSizes
  }

  async savedPassphrase(): Promise<string | null> {
    return ((await this.request('GET', 'passphrase')).data as { passphrase: string | null }).passphrase
  }

  async demo(kind: DemoKind | null): Promise<boolean> {
    return (await this.request('POST', 'demo', { kind })).status === 200
  }

  async demoSpeed(kmh: number): Promise<boolean> {
    return (await this.request('POST', 'demo-speed', { kmh })).status === 200
  }

  async volume(level: number): Promise<boolean> {
    return (await this.request('POST', 'volume', { level })).status === 200
  }

  async windowsLocation(): Promise<WindowsLocation> {
    return (await this.request('POST', 'windows-location', {})).data as WindowsLocation
  }

  async checkUpdates(): Promise<boolean> {
    return (await this.request('POST', 'check-updates', {})).status === 200
  }

  // The GPS output's commands answer {outcome} (gpsApi.ts), with 200 for accepted, no-change and setup-opened.
  private async command(path: string, body: unknown): Promise<CommandOutcome> {
    return ((await this.request('POST', path, body)).data as { outcome?: CommandOutcome }).outcome ?? 'invalid'
  }

  async gpsMethod(method: GpsMethod, generation: number): Promise<CommandOutcome> {
    return this.command('gps-method', { method, generation })
  }

  async gpsEnabled(enabled: boolean): Promise<CommandOutcome> {
    return this.command('gps-enabled', { enabled })
  }

  async openUsbSetup(intent: SetupIntent): Promise<CommandOutcome> {
    return this.command('usb-setup', { action: 'open', intent })
  }

  async usbSetupAction(operationId: number, action: SetupAction, step?: SetupStep): Promise<CommandOutcome> {
    return this.command('usb-setup', step ? { action, operationId, step } : { action, operationId })
  }

  async driveMode(on: boolean): Promise<boolean> {
    return (await this.request('POST', 'drive-mode', { on })).status === 200
  }

  async track(action: TrackAction): Promise<boolean> {
    return (await this.request('POST', 'track', { action })).status === 200
  }

  async showAltscreenFrame(view?: string): Promise<boolean> {
    return (await this.request('POST', 'altscreen-frame', view ? { view } : {})).status === 200
  }

  async forget(): Promise<boolean> {
    return (await this.request('POST', 'forget', {})).status === 200
  }

  async pairIphone(): Promise<boolean> {
    return (await this.request('POST', 'pair-iphone', {})).status === 200
  }

  async addFirewallRule(): Promise<boolean> {
    return (await this.request('POST', 'firewall-rule', {})).status === 200
  }

  async checkSetup(): Promise<void> {
    await this.request('POST', 'setup-check', {})
  }

  async keyBindings(profile?: string): Promise<ControlsData | null> {
    const { status, data } = await this.request('GET', profile ? `controls?profile=${encodeURIComponent(profile)}` : 'controls')
    return status === 200 ? (data as ControlsData) : null
  }

  async captureInput(): Promise<string | null> {
    return (await this.request('POST', 'input/capture', {})).data.name ?? null
  }

  async cancelCapture(): Promise<void> {
    await this.request('POST', 'input/capture/cancel', {})
  }

  async saveKeyBindings(changes: Record<string, string>, profile?: string): Promise<SaveOutcome> {
    return this.saveTo('controls', changes, profile)
  }

  private async saveTo(path: 'settings' | 'controls', changes: Record<string, string>, profile?: string): Promise<SaveOutcome> {
    const { status, data } = await this.request('POST', path, { changes, profile })
    if (status === 200) return { ok: true, applies: data.applies ?? {} }
    if (status === 400 && data.errors) return { ok: false, errors: data.errors }
    throw new ApiError(data.error ?? `saving failed (${status})`)
  }

  async connect(): Promise<string | null> {
    const { status, data } = await this.request('POST', 'connect', {})
    return status === 200 ? null : (data.error ?? `failed (${status})`)
  }

  async reconnect(): Promise<void> {
    await this.request('POST', 'reconnect', {})
  }

  async disconnect(): Promise<void> {
    await this.request('POST', 'disconnect', {})
  }

  async show(screen: Screen): Promise<boolean> {
    return (await this.request('POST', 'screen', { screen })).status === 200
  }

  async window(name: WindowName, visible: boolean): Promise<boolean> {
    return (await this.request('POST', 'window', { name, visible })).status === 200
  }

  async control(action: string, down: boolean): Promise<void> {
    await this.request('POST', 'control', { action, down })
  }

  async key(name: string, phase: KeyPhase, everything: boolean): Promise<void> {
    await this.request('POST', 'key', { name, phase, everything })
  }
  async keyboardFocus(client: string, focused: boolean): Promise<void> {
    await this.request('POST', 'keyboard-focus', { client, focused })
  }

  async altscreen(content: AltscreenContent): Promise<boolean> {
    return (await this.request('POST', 'altscreen', { content })).status === 200
  }

  async open(place: WindowsPlace, from?: string): Promise<boolean> {
    return (await this.request('POST', 'open', { place, from })).status === 200
  }

  async support(action: SupportAction): Promise<boolean> {
    return (await this.request('POST', 'support', { action })).status === 200
  }

  async actualSize(window: PictureWindow): Promise<boolean> {
    return (await this.request('POST', 'window-size', { actual: true, window })).status === 200
  }

  async openInBrowser(url?: string): Promise<boolean> {
    return (await this.request('POST', 'open-in-browser', url === undefined ? {} : { url })).status === 200
  }

  /**
   * Calls [onState] with the state now and on every change, over server-sent events.
   * While the stream fails it polls instead, and tells [onLost] whether the app is gone or answers with an error.
   * Returns a function that stops it.
   */
  subscribe(onState: (state: AppState) => void, onLost: (lost: Lost) => void): () => void {
    let source: EventSource | null = null
    let poll: number | undefined
    let stopped = false
    const open = () => {
      source = new EventSource('/api/events')
      source.onmessage = (event) => {
        onLost(false)
        onState(JSON.parse(event.data) as AppState)
      }
      source.onerror = () => {
        onLost('gone')
        source?.close()
        if (!stopped) poll = window.setTimeout(retry, 2000)
      }
    }
    const retry = async () => {
      try {
        onState(await this.state())
        onLost(false)
        open()
      } catch (error) {
        onLost(error instanceof ApiError ? 'failing' : 'gone')
        if (!stopped) poll = window.setTimeout(retry, 2000)
      }
    }
    // The back/forward cache closes the stream while it keeps the page, and no error reports it.
    const back = (event: PageTransitionEvent) => {
      if (!event.persisted || stopped) return
      source?.close()
      window.clearTimeout(poll)
      open()
    }
    open()
    window.addEventListener('pageshow', back)
    return () => {
      stopped = true
      source?.close()
      window.clearTimeout(poll)
      window.removeEventListener('pageshow', back)
    }
  }
}
