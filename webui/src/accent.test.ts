import { afterEach, describe, expect, it } from 'vitest'
import { applyAccent, applySkin, applyTint, tintFor } from './accent'

afterEach(() => {
  document.documentElement.style.removeProperty('--accent')
  document.documentElement.removeAttribute('data-tint')
  document.documentElement.removeAttribute('data-skin')
})

describe('applySkin', () => {
  // Fluent's stylesheets apply under data-skin="fluent" (styles/fluent/).
  it('names the skin where the stylesheet reads it, fluent for anything else', () => {
    applySkin('classic')
    expect(document.documentElement.dataset.skin).toBe('classic')

    applySkin('aqua')
    expect(document.documentElement.dataset.skin).toBe('fluent')
  })
})

describe('tintFor', () => {
  const look = { skin: 'classic', theme: 'system', tint: 'teal', controlsTint: 'black' }

  it('gives Classic its tint, and the controls window its own', () => {
    expect(tintFor(look, false, true)).toBe('teal')
    expect(tintFor(look, true, true)).toBe('black')
  })

  // Fluent is light or dark: the white palette or the black one, whatever tint Classic keeps.
  it('gives Fluent the white palette when light and the black one when dark', () => {
    const fluent = { ...look, skin: 'fluent' }
    expect(tintFor({ ...fluent, theme: 'light' }, false, true)).toBe('white')
    expect(tintFor({ ...fluent, theme: 'dark' }, false, false)).toBe('black')
  })

  it('follows Windows app mode with system', () => {
    const fluent = { ...look, skin: 'fluent', theme: 'system' }
    expect(tintFor(fluent, false, true)).toBe('black')
    expect(tintFor(fluent, false, false)).toBe('white')
  })

  // The controls window is dark in every skin and theme (owner, 2026-12-01).
  it('keeps the controls window dark in Fluent, even when light', () => {
    expect(tintFor({ ...look, skin: 'fluent', theme: 'light', controlsTint: 'white' }, true, false)).toBe('black')
  })
})

describe('applyTint', () => {
  // ui.tint picks the palette of greys the stylesheet keeps for each data-tint (tints.css).
  it('names the tint where the stylesheet reads it', () => {
    for (const tint of ['black', 'teal', 'white', 'dracula']) {
      applyTint(tint)

      expect(document.documentElement.dataset.tint).toBe(tint)
    }
  })

  it('takes slate, the default, for a tint no palette has', () => {
    for (const tint of ['pink', 'warm']) {
      applyTint('teal')
      applyTint(tint)

      expect(document.documentElement.dataset.tint).toBe('slate')
    }
  })
})

describe('applyAccent', () => {
  // ui.accent colours both pages: every shade in the stylesheet is made from --accent.
  it('puts the accent colour where the stylesheet reads it', () => {
    applyAccent('#30d158')

    expect(document.documentElement.style.getPropertyValue('--accent')).toBe('#30d158')
  })

  it('keeps the stylesheet own colour for anything that is not #rrggbb', () => {
    applyAccent('#30d158')
    applyAccent('url(evil)')
    applyAccent(undefined)

    expect(document.documentElement.style.getPropertyValue('--accent')).toBe('#30d158')
  })
})
