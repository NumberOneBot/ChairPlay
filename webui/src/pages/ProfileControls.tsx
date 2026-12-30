// The Input page's profiles: which one's bindings the page shows and saves, and a key deck to manage them.
// The deck uses the GPS track's transport keys (track.css).
import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { ControlsData } from '../inputApi'
import { Group, Row } from '../shell/controls'
import { Field, Select } from '../shell/fields'
import { ReconnectIcon } from '../shell/icons'
import { CopyIcon, EraserIcon, PencilIcon, TrashIcon } from '../shell/lucideIcons'

/** Marks a profile another app holds, as the window's title does: a list's option takes no icons. */
const LOCK = ' 🔒'

/** The profile's name and its deck. While renaming, a field styled like the list replaces it, the name selected. */
export function ProfileControls({ data, save, choose, error, notice }: {
  data: ControlsData
  save: (changes: Record<string, string>) => Promise<boolean>
  /** Another profile picked in the list. */
  choose: (profile: string) => void
  /** Why the app refused the last choice, copy, rename, or delete. */
  error?: string
  /** A notice about the chosen profile, first in the section. */
  notice?: ReactNode
}) {
  const profile = data.profile ?? 'Default'
  const inForce = data.held?.[0]
  const held = data.held?.includes(profile) ?? false
  const fixed = profile === 'Default'
  const [renaming, setRenaming] = useState(false)
  const box = useRef<HTMLSpanElement>(null)
  useEffect(() => {
    const field = box.current?.querySelector('input')
    field?.focus()
    field?.select()
  }, [renaming])

  const changed = Object.entries(data.actions).filter(([, action]) => action.keys.join() !== action.defaults.join())
  const bound = Object.entries(data.actions).filter(([, action]) => action.keys.join() !== action.fixed.join())
  const locked = (action: string) => (held ? `${action} it when the other app gives it back` : null)
  const key = (testId: string, icon: ReactNode, label: string, title: string, disabled: boolean, onClick: () => void) => (
    <button type="button" className="key" data-testid={testId} title={title} disabled={disabled} onClick={onClick}>
      {icon}
      {label}
    </button>
  )

  return (
    <>
      {/* Another app opens the page here (POST screen, keyboard#bindings). */}
      <Group title={inForce ? `Bindings · ${inForce}${LOCK}` : 'Bindings'} id="bindings" />
      {notice}
      <Row label="Profile">
        {renaming ? (
          // Esc leaves the name as it was; a name left as it was ends the renaming, as one saved does.
          <span
            ref={box}
            onKeyDown={(event) => {
              if (event.key !== 'Escape') return
              event.preventDefault()
              event.stopPropagation()
              setRenaming(false)
            }}
            onBlur={(event) => {
              if ((event.target as HTMLInputElement).value.trim() === profile) setRenaming(false)
            }}
          >
            <Field
              label="Profile name"
              className="w280 profile-name"
              value={profile}
              error={error}
              testId="profile-name"
              onCommit={async (name) => {
                const saved = await save({ 'profile.rename': profile, 'profile.to': name.trim() })
                if (saved) setRenaming(false)
                return saved
              }}
            />
          </span>
        ) : (
          <>
            <Select
              label="Profile"
              testId="profile"
              className="w280"
              value={profile}
              options={(data.profiles ?? [profile]).map((name) => [name, data.held?.includes(name) ? name + LOCK : name] as const)}
              onChange={choose}
            />
            {error && <span className="errtext">{error}</span>}
          </>
        )}
      </Row>
      <Row className="track-keys-row">
        <span className="track-keys profile-keys" role="group" aria-label="Profile actions">
          {key('profile-copy', <CopyIcon />, 'Copy', `Copy the ${profile} profile`, false, () => void save({ 'profile.copy': profile }))}
          {key('profile-rename', <PencilIcon />, 'Rename',
            fixed ? 'The Default profile keeps its name' : (locked('Rename') ?? `Rename the ${profile} profile`),
            fixed || held || renaming, () => setRenaming(true))}
          {key('profile-delete', <TrashIcon />, 'Delete', fixed ? 'The Default profile stays' : (locked('Delete') ?? `Delete the ${profile} profile`),
            fixed || held, () => void save({ 'profile.delete': profile }))}
          {/* Every action back to its defaults in one save, as each row's Reset does for its own.
              Only on Default: another profile keeps its own keys, though each row's Reset still works. */}
          {key('keys-reset-all', <ReconnectIcon />, 'Defaults', !fixed ? 'Choose the Default profile first'
            : changed.length === 0 ? 'All controls are the defaults' : 'Use the defaults for every action',
            !fixed || changed.length === 0, () => void save(Object.fromEntries(changed.map(([name, action]) => [name, action.defaults.join(', ')]))))}
          {/* Every binding off but the pinned keys, for a profile with none of the defaults. */}
          {key('keys-clear-all', <EraserIcon />, 'Clear all',
            bound.length === 0 ? 'Only the media keys are bound' : 'Remove every binding but the media keys',
            bound.length === 0, () => void save(Object.fromEntries(bound.map(([name, action]) => [name, action.fixed.join(', ')]))))}
        </span>
      </Row>
    </>
  )
}
