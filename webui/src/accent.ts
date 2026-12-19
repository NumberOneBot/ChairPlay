/**
 * Colors both pages with ui.accent: every accent shade in the stylesheets (styles/base.css) derives from --accent.
 * Anything but #rrggbb keeps the stylesheet's own color.
 */
export function applyAccent(accent: string | undefined) {
  if (accent && /^#[0-9a-fA-F]{6}$/.test(accent)) document.documentElement.style.setProperty('--accent', accent)
}

/** ui.tint's palettes (styles/tints.css); white is the light theme. */
const TINTS = ['black', 'graphite', 'slate', 'teal', 'white', 'dracula']

/** The default tint, also used for a tint with no palette. */
export const DEFAULT_TINT = 'slate'

/** Greys both pages with ui.tint: the stylesheet keeps a palette for each data-tint on the root. */
export function applyTint(tint: string | undefined) {
  document.documentElement.dataset.tint = tint && TINTS.includes(tint) ? tint : DEFAULT_TINT
}

/**
 * Applies ui.skin: Classic, or Fluent by default and before the state arrives.
 * Fluent's stylesheets (styles/fluent/) apply under data-skin="fluent".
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
 * The palette of greys a page takes.
 *  - Classic: ui.tint, or the controls window's own tint.
 *  - Fluent: white or black by its theme, or by Windows' app mode ([systemDark]) for system.
 * The controls window is dark in every Fluent theme.
 */
export function tintFor(look: Look, controlsPage: boolean, systemDark: boolean): string {
  if (look.skin !== 'fluent') return controlsPage ? look.controlsTint : look.tint
  if (controlsPage) return 'black'
  const dark = look.theme === 'dark' || (look.theme !== 'light' && systemDark)
  return dark ? 'black' : 'white'
}
