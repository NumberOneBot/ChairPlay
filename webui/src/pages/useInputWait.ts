import { useEffect, useRef, useState } from 'react'
import type { Backend, ControlsData } from '../api'
import { isAxis, wholeAxis } from './inputNames'
import { bindingName, isModifier } from './keyNames'

/** Why a fixed key stays where it is. */
export const FIXED_REASON: Record<string, string> = {
  mediaprevious: "The keyboard's Previous track key always goes back a track",
  mediaplaypause: "The keyboard's Play/Pause key always plays or pauses",
  medianext: "The keyboard's Next track key always skips a track",
}

/** The actions that take only an axis, bound whole (ControlAction's analog ones). */
export const ANALOG_ACTIONS = new Set(['key.steering', 'key.cursor.move'])

/** MouseEvent.button to input.properties' name: the middle, right, back (XButton1), and forward (XButton2) buttons. */
const MOUSE_BUTTONS: Record<number, string> = { 1: 'Mouse Middle', 2: 'Mouse Right', 3: 'Mouse Back', 4: 'Mouse Forward' }

/** A chip waiting for the next input: in place of the one at [index], or after the last when it is null. */
export interface Wait {
  action: string
  index: number | null
}

/**
 * The wait for an input. While it lasts, a key on the page or the next joystick input from the app, whichever comes
 * first, fills the chip; Esc cancels both. Every way the wait ends tells the app to stop listening, so no joystick
 * stays dead.
 */
export function useInputWait(
  data: ControlsData | null,
  backend: Backend,
  saveKeys: (action: string, names: string[]) => Promise<boolean>,
) {
  const [wait, setWait] = useState<Wait | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const latest = useRef({ data, saveKeys })
  latest.current = { data, saveKeys }
  // The last cancel's request: the next capture waits for it.
  const cancelled = useRef<Promise<unknown>>(Promise.resolve())

  function begin(action: string, index: number | null) {
    setNotice(null)
    setWait({ action, index })
  }

  useEffect(() => {
    if (!wait) return
    let over = false
    const stop = () => {
      over = true
      setWait(null)
      setNotice(null)
    }
    // The name [name] in place of the waiting chip, or after the last.
    const take = (input: string) => {
      // The cursor's Move takes a gamepad's stick whole, whichever way it moved (owner, 2026-12-12).
      if (wait.action === 'key.cursor.move') {
        const side = /^Pad (Left|Right)[XY][+-]?$/.exec(input)?.[1]
        if (!side) {
          setWait({ ...wait })
          return setNotice('Move a gamepad stick')
        }
        input = `Pad ${side}Stick`
      }
      const analog = ANALOG_ACTIONS.has(wait.action) && wait.action !== 'key.cursor.move'
      const name = analog ? wholeAxis(input) : input
      const { data: current, saveKeys: save } = latest.current
      if (!current?.actions[wait.action]) return stop()
      const lower = name.toLowerCase()
      const owner = Object.entries(current.actions).find(
        ([key, action]) => key !== wait.action && action.fixed.some((fixed) => fixed.toLowerCase() === lower),
      )
      if (owner) return setNotice(FIXED_REASON[lower])
      // The app would refuse it in input.properties' words; a new wait asks the app for the next input again.
      if (analog && !isAxis(name)) {
        setWait({ ...wait })
        return setNotice(wait.action === 'key.steering' ? "Keys and buttons don't steer" : "Keys and buttons don't move the cursor")
      }
      const before = current.actions[wait.action].keys
      const names = [...before]
      if (wait.index === null) names.push(name)
      else names[wait.index] = name
      // An input the action has already is not a second one.
      const unique = names.filter(
        (key, index) => names.findIndex((other) => other.toLowerCase() === key.toLowerCase()) === index,
      )
      stop()
      if (unique.join() !== before.join()) void save(wait.action, unique)
    }
    // While a chip waits, every key press is the page's: none reaches CarPlay, the shell, or the window's menu.
    const onKey = (event: KeyboardEvent) => {
      event.preventDefault()
      event.stopPropagation()
      const plain = !event.ctrlKey && !event.altKey && !event.shiftKey && !event.metaKey
      if (event.code === 'Escape' && plain) return stop()
      if (isModifier(event.code)) return
      const name = bindingName(event)
      if (!name) return setNotice("This key can't be used")
      take(name)
    }
    // A mouse button but the left one, which clicks the page (owner, 2026-12-12); its menu stays shut meanwhile.
    const onMouse = (event: MouseEvent) => {
      const name = MOUSE_BUTTONS[event.button]
      if (!name) return
      event.preventDefault()
      event.stopPropagation()
      take(name)
    }
    const noMenu = (event: MouseEvent) => event.preventDefault()
    // The settings view is hidden, not unmounted, when the user goes back to CarPlay; a reload skips cleanup.
    const onHidden = () => {
      if (document.hidden) stop()
    }
    window.addEventListener('keydown', onKey, true)
    window.addEventListener('mousedown', onMouse, true)
    window.addEventListener('contextmenu', noMenu, true)
    document.addEventListener('visibilitychange', onHidden)
    window.addEventListener('pagehide', stop)
    // The app serves requests on a thread pool, and a cancel ends whatever wait is current: ask for this capture only
    // once the last cancel has settled, or it could end this wait.
    void cancelled.current
      .then(() => (over ? null : backend.captureInput()))
      .then((name) => {
        if (over) return
        if (name) take(name)
        else stop()
      })
      .catch(() => {
        if (!over) stop()
      })
    return () => {
      over = true
      window.removeEventListener('keydown', onKey, true)
      window.removeEventListener('mousedown', onMouse, true)
      window.removeEventListener('contextmenu', noMenu, true)
      document.removeEventListener('visibilitychange', onHidden)
      window.removeEventListener('pagehide', stop)
      cancelled.current = backend.cancelCapture().catch(() => undefined)
    }
  }, [wait, backend])

  return { wait, notice, begin }
}
