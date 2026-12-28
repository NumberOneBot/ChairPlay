import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
import type { AppState, Backend } from '../api'
import { AltScreenPage } from '../pages/AltScreenPage'
import { AboutPage } from '../pages/AboutPage'
import { ApplicationPage } from '../pages/ApplicationPage'
import { AudioPage } from '../pages/AudioPage'
import { CarPlayPage } from '../pages/CarPlayPage'
import { GpsPage } from '../pages/GpsPage'
import { ConnectionPage } from '../pages/ConnectionPage'
import { KeyboardPage } from '../pages/KeyboardPage'
import { GetStarted } from '../setup/GetStarted'
import { setupSteps } from '../setup/steps'
import { Message } from './controls'
import { SECTIONS, type Section } from './sections'
import { SupportCard } from './SupportCard'
import { Toolbar } from './Toolbar'
import { useBlurWhenHidden } from './useBlurWhenHidden'
import { useKeyboardFocus } from './useKeyboardFocus'
import { useKeysToApp } from './useKeysToApp'
import { useSettings } from './useSettings'
import { useKeyBindings } from './useKeyBindings'
import { Waiting } from './Waiting'

export type { Section } from './sections'

/**
 * The main window when CarPlay doesn't cover it: toolbar, section list, and the chosen section's settings.
 *
 * Get started replaces the settings until an iPhone has connected, or when Show again asks for it.
 * Escape shows CarPlay when it can, unless a page used the key itself.
 */
export function Shell({ state, backend }: { state: AppState; backend: Backend }) {
  const [section, setSection] = useState<Section>('connection')
  const page = useRef<HTMLDivElement>(null)
  // Which way the selection last moved, so Fluent's pill enters from the side it left (motion.css).
  const [move, setMove] = useState<'up' | 'down'>('down')
  // Clicking the open tab scrolls its page back to the top.
  const choose = (id: Section) => {
    if (id === section) return page.current?.scrollTo?.({ top: 0, behavior: 'smooth' })
    const place = (of: Section) => SECTIONS.findIndex((item) => item.id === of)
    setMove(place(id) < place(section) ? 'up' : 'down')
    setSection(id)
  }
  // Another app asked for a page (POST screen): each request opens it once, and the user's choice stands after it.
  // "keyboard#bindings" also scrolls to that group of the page.
  const asked = state.settingsPage
  const [group, setGroup] = useState<string | null>(null)
  useEffect(() => {
    const [name, anchor] = asked?.id.split('#') ?? []
    const item = SECTIONS.find(({ id }) => id === name)
    if (!item) return
    if (!anchor || item.id !== section) choose(item.id)
    setGroup(anchor ?? null)
  }, [asked?.asked])
  // Every page opens at its top, however far the previous one was scrolled.
  useLayoutEffect(() => {
    if (page.current) page.current.scrollTop = 0
  }, [section])
  // Each render looks for the group asked for until its page has read its data and shows it.
  useLayoutEffect(() => {
    const target = group && document.getElementById(group)
    if (!target) return
    target.scrollIntoView()
    setGroup(null)
  })
  // Get started shows by itself until the setup is done, unless skipped; Show again always opens it.
  const [guide, setGuide] = useState<'auto' | 'shown' | 'skipped'>('auto')
  const [joinFailureSeen, setJoinFailureSeen] = useState<string | null>(null)
  const ids = useId()
  const showable = state.canShowCarPlay && state.embedded
  const settings = useSettings(backend, state.settingsVersion)
  const bindings = useKeyBindings(backend)
  const guiding = guide === 'shown' || (guide === 'auto' && !state.setupDone)
  const steps = guiding ? setupSteps(state, joinFailureSeen) : null
  const showGuide = () => setGuide('shown')
  // About opens before the settings are read; every other page waits for them.
  const pageFor = (open: Section) => {
    const props = { state, backend, settings }
    if (open === 'about') return <AboutPage {...props} onShowGuide={showGuide} />
    if (!settings.data) return null
    switch (open) {
      case 'connection':
        return <ConnectionPage {...props} onShowGuide={showGuide} />
      case 'carplay':
        return <CarPlayPage {...props} />
      case 'altscreen':
        return <AltScreenPage {...props} />
      case 'keyboard':
        return <KeyboardPage {...props} bindings={bindings} />
      case 'audio':
        return <AudioPage {...props} />
      case 'gps':
        return <GpsPage {...props} />
      case 'application':
        return <ApplicationPage {...props} />
    }
  }

  // Forget this iPhone undoes the setup, so Get started comes back even if it was skipped.
  useEffect(() => {
    if (!state.setupDone) setGuide((current) => (current === 'skipped' ? 'auto' : current))
  }, [state.setupDone])

  // F11, F12 and the app's other keys work over the settings as over CarPlay.
  useKeysToApp(backend, false)
  useKeyboardFocus(backend, state.controls?.globalKeyboard?.enabled === true)
  useBlurWhenHidden()

  useEffect(() => {
    if (!showable) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !event.defaultPrevented) backend.show('carplay')
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [backend, showable])

  // While the app connects by itself, show black until CarPlay covers the window.
  // Under CarPlay the hidden view draws the settings, because it shows its last frame again as it comes back.
  if (state.waiting && state.screen !== 'carplay') return <Waiting state={state} backend={backend} />

  return (
    <div className="shell">
      <Toolbar state={state} backend={backend} guide={steps} />
      {steps ? (
        <div className="body setup-body">
          {settings.data && (
            <GetStarted
              state={state}
              backend={backend}
              settings={settings}
              steps={steps}
              onPasswordSaved={() => setJoinFailureSeen(state.error?.at ?? null)}
              onSkip={() => setGuide('skipped')}
            />
          )}
        </div>
      ) : (
        <div className="body">
          <nav className="nav" role="tablist" aria-orientation="vertical" aria-label="Settings" data-move={move}>
            {SECTIONS.map(({ id, title, icon }) => (
              <button
                key={id}
                type="button"
                role="tab"
                id={`${ids}-tab-${id}`}
                aria-controls={`${ids}-page`}
                aria-selected={section === id}
                className={section === id ? 'sel' : ''}
                aria-label={title}
                title={title}
                data-testid={`tab-${id}`}
                onClick={() => choose(id)}
              >
                {icon}
                <span className="label">{title}</span>
              </button>
            ))}
          </nav>
          <div ref={page} className="page" role="tabpanel" id={`${ids}-page`} aria-labelledby={`${ids}-tab-${section}`}>
            <div className="page-inner">
              {state.supportDue && <SupportCard backend={backend} />}
              {settings.loadError && (
                <Message tone="bad" head="Couldn't read the settings." text={settings.loadError} />
              )}
              {pageFor(section)}
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
