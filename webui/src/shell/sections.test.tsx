import { describe, expect, it } from 'vitest'
import { sectionOf } from './sections'

// The bar's list of what waits for a restart names each setting's page.
describe('sectionOf', () => {
  it('puts the log settings on Application, whatever their key starts with', () => {
    expect(sectionOf('altscreen.card.area')).toBe('altscreen')
    expect(sectionOf('log.level')).toBe('application')
    expect(sectionOf('updates.check.on.start')).toBe('about')
  })

  // Typing into the iPhone is set beside the key bindings, so the bar's list of what waits names that page.
  it('puts the keyboard text input on Keyboard', () => {
    expect(sectionOf('keyboard.text.input')).toBe('keyboard')
  })

  // The bar names Application for the settings browser's port and network, which wait for a restart.
  it("puts the app's own settings on Application", () => {
    for (const key of ['ui.tint', 'ui.port', 'ui.network', 'window.always.on.top',
      'window.front.on.call', 'altscreen.always.on.top', 'controls.always.on.top']) {
      expect(sectionOf(key)).toBe('application')
    }
    expect(sectionOf('window.width')).toBe('carplay')
    expect(sectionOf('altscreen.width')).toBe('altscreen')
  })
})
