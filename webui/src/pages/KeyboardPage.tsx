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
import { SettingSwitch } from './SettingSwitch'
import { CURSOR_GROUP, keyGroups } from './keyGroups'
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
  const numberField = (key: string, label: string, disabled = false) => (
    <Field
      label={label}
      className="n3"
      value={value(key)}
      placeholder=""
      error={errors[key]}
      onCommit={(text) => save({ [key]: text })}
      testId={key}
      disabled={disabled}
    />
  )
  const wheelOff = value('wheel.action') === 'none'
  // A profile that binds Cursor is a cursor mode's, told by its binding, not its name (owner, 2026-12-12).
  const cursorProfile = (data?.actions['key.cursor']?.keys.length ?? 0) > 0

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
        <SettingSwitch data={data} save={save} setting="global.enabled" testId="global-shortcuts"
          checked={data.settings['global.enabled'] === 'true'} label="Global keyboard shortcuts"
          hint="Use these shortcuts while another app has focus, except the media keys; that app also receives the keys"
          problem={errors['global.enabled'] || state.controls?.globalKeyboard?.error} />
      </WhenSupported>
      {/* The gamepad and wheel are read by the app itself, so they need no system's global keyboard. */}
      <SettingSwitch data={data} save={save} setting="global.joysticks" testId="global-joysticks"
        checked={data.settings['global.joysticks'] === 'true'} label="Global controllers"
        hint="Use the gamepad and wheel inputs while another app has focus; that app also receives them"
        problem={errors['global.joysticks']} />
      {/* Another app's profile keeps to the keys that bring CarPlay back while the car's screen lacks it (owner, 2026-12-16). */}
      <SettingSwitch data={data} save={save} setting="held.screen.lock" testId="held-screen-lock"
        checked={data.settings['held.screen.lock'] !== 'false'} label="Limit another app's profile"
        hint="While the car's screen shows its own picture, only the car screen and Siri keys act; with the car switched off or the app's window not in front, none"
        problem={errors['held.screen.lock']} />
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
          testId="wheel.action"
        />
        {errors['wheel.action'] && <span className="errtext">{errors['wheel.action']}</span>}
      </Row>
      {/* The step and the direction, the knob's turn's two parts, in one row (owner, 2026-12-12) */}
      <Row label="Knob step" title={wheelOff ? 'Choose Knob first' : 'Wheel notches for one knob step, and which way the knob turns'}>
        {numberField('wheel.notches.per.step', 'Knob step', wheelOff)}
        <span className="unit">notches</span>
        <span className="gap" />
        <Switch
          label="Invert"
          checked={value('wheel.invert') === 'true'}
          onChange={(checked) => void save({ 'wheel.invert': String(checked) })}
          disabled={wheelOff}
          testId="wheel.invert"
        />
      </Row>
      {/* Held inputs' repeats (key.repeat.every, key.zoom.repeat.every, joystick.repeat.*) are input.properties' only,
          their defaults Windows' keyboard repeat (owner, 2026-12-12). The bindings below are the profile's (owner, 2026-12-11) */}
      {/* A profile that binds Cursor is a cursor mode's, told by its binding, not its name (owner, 2026-12-12) */}
      <ProfileControls
        data={data}
        keysLocked={state.controls?.profileLocked === true}
        save={save}
        error={errors['input.profile']}
        notice={cursorProfile && (
          <Message
            tone="info"
            head="Used while the cursor is on."
            text="These bindings are added to the app's own profile and win where both bind the same input."
            testId="cursor-profile"
          />
        )}
      />
      {keyGroups().filter(([group]) => group !== CURSOR_GROUP || cursorProfile).map(([group, actions, note]) => (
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
