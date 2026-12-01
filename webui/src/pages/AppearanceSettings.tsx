import { DEFAULT_TINT } from '../accent'
import type { AppState } from '../api'
import { Group, Row, Segmented, type Choice } from '../shell/controls'
import { Swatches } from '../shell/Swatches'
import type { Settings } from '../shell/useSettings'
import { Changed, pendingOf } from './parts'

/** ui.skin: ChairPlay's own look, or Windows 11's Fluent (owner, 2026-12-01). */
const SKINS: readonly Choice[] = [
  ['classic', 'Classic'],
  ['fluent', 'Fluent'],
]

/** ui.tint's palettes (styles/tints.css), Classic's Theme: the light one first, slate the default (DEFAULT_TINT). */
const TINTS: readonly Choice[] = [
  ['white', 'White'],
  ['black', 'Black'],
  ['graphite', 'Graphite'],
  ['slate', 'Slate'],
  ['teal', 'Teal'],
  ['dracula', 'Dracula'],
]

/** ui.theme, Fluent's Theme: Windows' app mode, or one of its two. */
const THEMES: readonly Choice[] = [
  ['system', 'System', 'Follow the Windows app mode'],
  ['light', 'Light'],
  ['dark', 'Dark'],
]

/** ui.accent's swatches: today's blue first, then Apple's system colors (owner, 2026-12-01). */
const ACCENTS: readonly Choice[] = [
  ['#52c4ff', 'Blue'],
  ['#7d7aff', 'Indigo'],
  ['#bf5af2', 'Purple'],
  ['#ff5c8a', 'Pink'],
  ['#ff453a', 'Red'],
  ['#ff9f0a', 'Orange'],
  ['#ffd60a', 'Yellow'],
  ['#30d158', 'Green'],
]

/**
 * The look: the skin, its theme (Classic's tints or Fluent's light and dark), and the accent, which the HUD takes too
 * and which therefore applies after a restart.
 */
export function AppearanceSettings({ state, settings }: { state: AppState; settings: Settings }) {
  const save = (key: string) => (value: string) => settings.save({ [key]: value })
  const skin = settings.value('ui.skin') || 'classic'
  return (
    <>
      <Group title="Appearance" />
      <Row label="Skin">
        <Segmented label="Skin" value={skin} options={SKINS} onChange={save('ui.skin')} testId="app-skin" />
      </Row>
      <Row label="Theme">
        {skin === 'fluent' ? (
          <Segmented
            label="Theme"
            value={settings.value('ui.theme') || 'system'}
            options={THEMES}
            onChange={save('ui.theme')}
            testId="app-theme"
          />
        ) : (
          <Segmented
            label="Theme"
            value={settings.value('ui.tint') || DEFAULT_TINT}
            options={TINTS}
            onChange={save('ui.tint')}
            testId="app-tint"
          />
        )}
      </Row>
      <Row label="Accent" title="The color of chosen items, switches, and the HUD's route; applies after restart">
        <Swatches
          label="Accent"
          value={settings.value('ui.accent') || state.accent}
          options={ACCENTS}
          onChange={save('ui.accent')}
          testId="app-accent"
        />
        <Changed keys={['ui.accent']} pending={pendingOf(state)} />
      </Row>
    </>
  )
}
