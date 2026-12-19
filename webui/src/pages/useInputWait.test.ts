import { describe, expect, it } from 'vitest'
import type { ActionKeys } from '../api'
import { pickInput } from './useInputWait'

const action = (keys: string[], more: Partial<ActionKeys> = {}): ActionKeys => ({
  keys,
  defaults: [],
  fixed: [],
  analog: false,
  ...more,
})

const actions: Record<string, ActionKeys> = {
  'key.siri': action(['S']),
  'key.media.next': action(['N'], { fixed: ['Media Next'], fixedReason: 'reason from the app' }),
  'key.steer': action(['Pad LeftX'], { analog: true }),
  'key.cursor.move': action([], { analog: true }),
}

describe('pickInput', () => {
  it('adds the input after the last when the wait has no index', () => {
    expect(pickInput('Pad Y', { action: 'key.siri', index: null }, actions)).toEqual({ save: ['S', 'Pad Y'] })
  })

  it('replaces the input at the waiting index', () => {
    expect(pickInput('Pad Y', { action: 'key.siri', index: 0 }, actions)).toEqual({ save: ['Pad Y'] })
  })

  it('saves nothing when the action has the input already, whatever its case', () => {
    expect(pickInput('s', { action: 'key.siri', index: null }, actions)).toEqual({ save: null })
  })

  it('ends the wait without a save when the action or the data is gone', () => {
    expect(pickInput('Pad Y', { action: 'key.gone', index: null }, actions)).toEqual({ save: null })
    expect(pickInput('Pad Y', { action: 'key.siri', index: null }, undefined)).toEqual({ save: null })
  })

  it("gives another action's fixed key's reason and keeps waiting", () => {
    expect(pickInput('media next', { action: 'key.siri', index: null }, actions)).toEqual({
      notice: 'reason from the app',
    })
  })

  it('binds an axis whole to an analog action and refuses a button there', () => {
    expect(pickInput('Pad RightX+', { action: 'key.steer', index: 0 }, actions)).toEqual({ save: ['Pad RightX'] })
    expect(pickInput('Pad A', { action: 'key.steer', index: 0 }, actions)).toHaveProperty('refuse')
  })

  it("takes a stick whole for the cursor's Move and refuses anything else", () => {
    expect(pickInput('Pad RightY-', { action: 'key.cursor.move', index: null }, actions)).toEqual({
      save: ['Pad RightStick'],
    })
    expect(pickInput('Pad A', { action: 'key.cursor.move', index: null }, actions)).toHaveProperty('refuse')
  })
})
