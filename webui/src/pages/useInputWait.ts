import { useEffect, useRef, useState } from 'react'
import type { ActionKeys, Backend, ControlsData } from '../api'
import { isAxis, wholeAxis } from './inputNames'
import { bindingName, isModifier } from './keyNames'

/** MouseEvent.button to input.properties' name: the middle, right, back (XButton1), and forward (XButton2) buttons. */
const MOUSE_BUTTONS: Record<number, string> = { 1: 'Mouse Middle', 2: 'Mouse Right', 3: 'Mouse Back', 4: 'Mouse Forward' }

/** A chip waiting for the next input: in place of the one at [index], or after the last when it is null. */
export interface Wait {
  action: string
  index: number | null
}

/** What an input does to the waiting chip. */
export type InputPick =
  /** End the wait and save these names; null saves nothing, as the action is gone or already has the input. */
  | { save: string[] | null }
  /** Keep waiting, ask the app for the next input again, and say why this one does not fit. */
  | { refuse: string }
  /** Keep waiting and say why: another action keeps this input. */
  | { notice: string | null }

/** Decides what [input] does to the chip [wait] holds, from the Input page's [actions]. */
export function pickInput(input: string, wait: Wait, actions: Record<string, ActionKeys> | undefined): InputPick {
  const action = actions?.[wait.action]
  if (!actions || !action) return { save: null }
  // The cursor's Move takes a gamepad's stick whole, whichever way it moved.
  const stick = wait.action === 'key.cursor.move'
  let name = action.analog ? wholeAxis(input) : input
  if (stick) {
    const side = /^Pad (Left|Right)[XY][+-]?$/.exec(input)?.[1]
    if (!side) return { refuse: 'Move a gamepad stick' }
    name = `Pad ${side}Stick`
  }
  const lower = name.toLowerCase()
  const owner = Object.values(actions).find(
    (other) => other !== action && other.fixed.some((fixed) => fixed.toLowerCase() === lower),
  )
  if (owner) return { notice: owner.fixedReason ?? null }
  if (action.analog && !stick && !isAxis(name)) return { refuse: "Keys and buttons don't steer" }
  const names = [...action.keys]
  if (wait.index === null) names.push(name)
  else names[wait.index] = name
  // An input the action has already is not a second one.
  const unique = names.filter(
    (key, index) => names.findIndex((other) => other.toLowerCase() === key.toLowerCase()) === index,
  )
  return { save: unique.join() === action.keys.join() ? null : unique }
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
    // Puts the input in the waiting chip, or says why not.
    const take = (input: string) => {
      const { data: current, saveKeys: save } = latest.current
      const pick = pickInput(input, wait, current?.actions)
      if ('refuse' in pick) {
        // A new wait asks the app for the next input again.
        setWait({ ...wait })
        setNotice(pick.refuse)
      } else if ('notice' in pick) {
        setNotice(pick.notice)
      } else {
        stop()
        if (pick.save) void save(wait.action, pick.save)
      }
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
    // Any mouse button but the left one, which clicks the page; its menu stays shut meanwhile.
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
    // The app serves requests on a thread pool, and a cancel ends whatever wait is current.
    // So ask for this capture only once the last cancel has settled, or that cancel could end this wait.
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
