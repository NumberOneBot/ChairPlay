import { useEffect, useState } from 'react'
import type { Backend, ControlsData } from '../api'

/** The input bindings (input.properties), read as the settings are, so the input page draws them in its first pass. */
export interface KeyBindings {
  /** Undefined until the first read is in; null when this ChairPlay has no input.properties. */
  data: ControlsData | null | undefined
  /**
   * Reads them again, [profile]'s while another app holds one: the page as it opens, and after a save that may have
   * changed other actions.
   */
  reload(profile?: string): Promise<ControlsData | null>
}

export function useKeyBindings(backend: Backend): KeyBindings {
  const [data, setData] = useState<ControlsData | null | undefined>(undefined)
  const reload = async (profile?: string) => {
    const read = await backend.keyBindings(profile)
    setData(read)
    return read
  }
  useEffect(() => {
    void reload()
  }, [backend])
  return { data, reload }
}
