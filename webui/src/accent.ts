/**
 * Colours the page with ui.accent: every shade of the accent in the stylesheets (styles/base.css) is made from --accent, so setting it on
 * the root recolours both pages. Anything but #rrggbb leaves the stylesheet's own colour.
 */
export function applyAccent(accent: string | undefined) {
  if (accent && /^#[0-9a-fA-F]{6}$/.test(accent)) document.documentElement.style.setProperty('--accent', accent)
}

/** ui.tint's palettes (styles/tints.css); white is the light theme. */
const TINTS = ['black', 'graphite', 'slate', 'teal', 'white', 'dracula']

/** The default tint, and what a tint no palette has falls back to (owner, 2026-11-12). */
export const DEFAULT_TINT = 'slate'

/** Greys both pages with ui.tint: the stylesheet keeps a palette for each data-tint on the root. */
export function applyTint(tint: string | undefined) {
  document.documentElement.dataset.tint = tint && TINTS.includes(tint) ? tint : DEFAULT_TINT
}

/**
 * ui.skin: Fluent, the default (owner, 2026-12-05), whose stylesheets apply under data-skin="fluent" (styles/fluent/), or
 * Classic; Fluent too before the app's state has come.
 */
export function applySkin(skin: string | undefined) {
  document.documentElement.dataset.skin = skin === 'classic' ? 'classic' : 'fluent'
}

/** What a page's look is chosen from: the state's skin, Fluent's theme, and the two tints. */
export interface Look {
  skin: string
  theme: string
  tint: string
  controlsTint: string
}

/**
 * The palette of greys a page takes. Classic: ui.tint, or the controls window's own. Fluent is light or dark, the white
 * palette or the black one, by its theme or, with system, by Windows' app mode ([systemDark]); its controls window is
 * dark in every theme (owner, 2026-12-01).
 */
export function tintFor(look: Look, controlsPage: boolean, systemDark: boolean): string {
  if (look.skin !== 'fluent') return controlsPage ? look.controlsTint : look.tint
  if (controlsPage) return 'black'
  const dark = look.theme === 'dark' || (look.theme !== 'light' && systemDark)
  return dark ? 'black' : 'white'
}
