import { useEffect, useState } from 'react'
import type { AppState, Backend } from '../api'
import { InputRow } from './InputRow'
import { Group, Message, Row, Segmented, Switch } from '../shell/controls'
import { Field } from '../shell/fields'
import { ProfileControls } from './ProfileControls'
import type { Settings } from '../shell/useSettings'
import type { KeyBindings } from '../shell/useKeyBindings'
import { useInputWait } from './useInputWait'
import { TextInputSettings } from './TextInputSettings'
import { GlobalJoysticks, GlobalShortcuts } from './GlobalShortcuts'
import { keyGroups } from './keyGroups'
import { WhenSupported } from '../i18n/platform'

/**
 * The input bindings of input.properties (keys, gamepad and wheel buttons, axes), the wheel, and the key repeat.
 * Changes apply at once. A chip clicked waits for the next input and takes it; + waits for one more; a right-click
 * removes one. An input another action has moves here; Esc cancels the wait; the keyboard's track keys always do what
 * they say, so their chips are locked. The route id stays "keyboard".
 */
export function KeyboardPage({
  state,
  backend,
  settings,
  bindings,
}: {
  state: AppState
  backend: Backend
  settings: Settings
  bindings: KeyBindings
}) {
  const data = bindings.data ?? null
  const load = bindings.reload
  const [errors, setErrors] = useState<Record<string, string>>({})

  // The last bindings show at once; this catches a change made since, as by hand in input.properties, and the profile
  // another app takes up or gives back.
  useEffect(() => {
    void load()
  }, [backend, state.controls?.profile, state.controls?.profileHeld])

  async function save(changes: Record<string, string>) {
    const outcome = await backend.saveKeyBindings(changes)
    // A profile's copy, rename, or delete answers for the profile's own setting, input.profile.
    const keys = Object.keys(changes).map((key) => (key.startsWith('profile.') ? 'input.profile' : key))
    setErrors((current) => {
      const kept = Object.fromEntries(Object.entries(current).filter(([key]) => !keys.includes(key)))
      return outcome.ok ? kept : { ...kept, ...outcome.errors }
    })
    // Keys taken from other actions change those too: the list comes back from the app.
    if (outcome.ok) await load()
    return outcome.ok
  }

  const saveKeys = (action: string, keys: string[]) => save({ [action]: keys.join(', ') })
  const input = useInputWait(data, backend, saveKeys)

  if (bindings.data === undefined) return null
  if (!data)
    return <Message tone="warn" head="No key bindings." text="This ChairPlay has no input.properties to change." />

  const value = (key: string) => data.settings[key] ?? ''
  const numberField = (key: string, label: string) => (
    <Field
      label={label}
      className="n3"
      value={value(key)}
      placeholder=""
      error={errors[key]}
      onCommit={(text) => save({ [key]: text })}
      testId={key}
    />
  )

  return (
    <div className="keyboard">
      {/* As the CarPlay page's notice for another app's car display */}
      {data.held && (
        <Message
          tone="info"
          head={`Another app turned on the ${data.profile} profile.`}
          text="The profile chosen here comes back when it finishes."
          testId="profile-held"
        />
      )}
      {/* As Audio's Music group: the one setting here that waits (keyboard.text.input), named */}
      <Group title="General" note="Type in CarPlay applies at the next connection" />
      <WhenSupported feature="globalKeyboard">
        <GlobalShortcuts data={data} state={state} save={save} error={errors['global.enabled']} />
      </WhenSupported>
      <GlobalJoysticks data={data} state={state} save={save} error={errors['global.joysticks']} />
      <TextInputSettings state={state} settings={settings} />
      <Row title="Hold Alt to see them for a moment">
        <Switch
          label="Show keys on the buttons"
          checked={settings.value('ui.controls.keys') === 'true'}
          onChange={(checked) => settings.save({ 'ui.controls.keys': String(checked) })}
        />
      </Row>
      <Group title="Mouse" />
      <Row label="Wheel">
        <Segmented
          label="Wheel"
          value={value('wheel.action')}
          options={[
            ['knob', 'Knob'],
            ['none', 'Off'],
          ]}
          onChange={(chosen) => void save({ 'wheel.action': chosen })}
        />
        <span className="gap" />
        <Switch
          label="Invert"
          checked={value('wheel.invert') === 'true'}
          onChange={(checked) => void save({ 'wheel.invert': String(checked) })}
        />
        {errors['wheel.action'] && <span className="errtext">{errors['wheel.action']}</span>}
      </Row>
      <Row label="Wheel step" title="Wheel notches for one knob step">
        {numberField('wheel.notches.per.step', 'Wheel step')}
        <span className="unit">notches</span>
      </Row>
      {/* A held key repeats some 30 times a second: these steps take every Nth repeat (owner, 2026-11-11). A held gamepad
          or wheel input repeats by its own delay and rate, the keyboard as Windows says (owner, 2026-11-30). */}
      <Group title="Held inputs" />
      <Row label="Controller delay" title="How long a gamepad or wheel input is held before it repeats; the keyboard repeats as Windows' keyboard settings say">
        {numberField('joystick.repeat.delay', 'Controller delay')}
        <span className="unit">ms</span>
      </Row>
      <Row label="Controller rate" title="How many times a second a held gamepad or wheel input repeats">
        {numberField('joystick.repeat.rate', 'Controller rate')}
        <span className="unit">per second</span>
      </Row>
      <Row
        label="AltScreen zoom"
        title="Holding a zoom key, the AltScreen map zooms one step every N key repeats; more is slower, and 0 zooms once a press"
      >
        {numberField('key.zoom.repeat.every', 'AltScreen zoom')}
        <span className="unit">repeats per step</span>
      </Row>
      <Row label="Turn" title="Holding Turn forward or Turn back, the knob turns one step every N key repeats; more is slower">
        {numberField('key.repeat.every', 'Turn')}
        <span className="unit">repeats per step</span>
      </Row>
      {/* The bindings below are the profile's (owner, 2026-12-11) */}
      <ProfileControls data={data} save={save} error={errors['input.profile']} />
      {keyGroups().map(([group, actions, note]) => (
        <div key={group}>
          <Group title={group} note={note} />
          {actions.map(([key, label, title]) => {
            const action = data.actions[key]
            return (
              action && (
                <InputRow
                  key={key}
                  id={key}
                  label={label}
                  title={title}
                  action={action}
                  devices={data.devices ?? {}}
                  wait={input.wait}
                  notice={input.notice}
                  error={errors[key]}
                  onWait={(index) => input.begin(key, index)}
                  onSave={(names) => void saveKeys(key, names)}
                />
              )
            )
          })}
        </div>
      ))}
    </div>
  )
}
