import icon from '@icons/chairplay-256.png'
// Official service artwork: https://cdn.buymeacoffee.com/buttons/v2/default-black.png
import coffeeButton from '../assets/buy-me-a-coffee-dark.png'
import type { ReactNode } from 'react'
import type { AppState, Backend, BuildCommit, WindowsPlace } from '../api'
import { Group, Message, Row } from '../shell/controls'
import type { Settings } from '../shell/useSettings'
import { t } from '../i18n/texts'
import { CopyButton } from './messages'
import { UpdateSettings } from './UpdateSettings'

/** Download's icon, an arrow into a tray, drawn in the line of the shell's icons (icons.tsx). */
function DownloadIcon() {
  return (
    <svg viewBox="0 0 16 16" aria-hidden="true">
      <g fill="none" stroke="currentColor" strokeWidth="1.3" strokeLinecap="round" strokeLinejoin="round">
        <path d="M8 2.2v8M4.6 7 8 10.4 11.4 7" />
        <path d="M2.5 10.8v1.7a1.3 1.3 0 0 0 1.3 1.3h8.4a1.3 1.3 0 0 0 1.3-1.3v-1.7" />
      </g>
    </svg>
  )
}

function Commit({ commit }: { commit: BuildCommit | null }) {
  if (!commit) return <span className="hint">Not recorded</span>
  return (
    <>
      {commit.date} · <span className="mono">{commit.commit}</span>
    </>
  )
}

/** The Application page's head: the app's icon in the label column, its name and tagline in the value column. */
export function AboutHead() {
  return (
    <div className="about-head">
      <img src={icon} alt="" />
      <span className="about-name">ChairPlay</span>
      <span className="hint">{t('about.tagline')}</span>
    </div>
  )
}

/** The Application page's first group: which build this is, and the update checks. */
export function Version({ state, backend, settings }: { state: AppState; backend: Backend; settings: Settings }) {
  return (
    <>
      <Group title="Version" />
      {/* The release the last check found stays offered after its dialog closes, while it is newer than this build. */}
      {state.updateAvailable && (
        <Message tone="info" head={`ChairPlay ${state.updateAvailable} is available.`}
          text="Download it from its release page on GitHub.">
          <div className="acts">
            <button type="button" className="btn small" title="Open the latest release on GitHub"
              data-testid="app-update-download" onClick={() => backend.open('latest-release', 'app-update')}>
              <DownloadIcon />
              Download
            </button>
          </div>
        </Message>
      )}
      <div className="about">
        <UpdateSettings backend={backend} settings={settings}>
          <Row label="Build">
            {state.about.version && `${state.about.version} · `}
            <Commit commit={state.about.app} />
          </Row>
          <Row label="DiPlay core">
            <Commit commit={state.about.core} />
          </Row>
        </UpdateSettings>
      </div>
    </>
  )
}

/** The Application page's last groups: whose work it is built on, and where to get help. */
export function About({ state, backend, onShowGuide }: { state: AppState; backend: Backend; onShowGuide: () => void }) {
  // The links open in the browser, or the notices in Notepad; they are buttons that read as links.
  const link = (place: WindowsPlace, text: string, title?: string): ReactNode => (
    <button type="button" className="link" title={title} data-testid={`app-open-${place}`}
      onClick={() => backend.open(place, 'about')}>
      {text}
    </button>
  )
  return (
    <>
      <Group title="Credits" />
      <div className="about">
        <Row label="Author">{link('author', 'Oleksiy Strelets', "Open the author's GitHub profile")}</Row>
        {/* A row of its own, so the coffee button sits one row's spacing under the author. */}
        <Row>
          <button type="button" className="coffee-button" title="Open Buy Me a Coffee in your browser"
            onClick={() => backend.open('buy-me-a-coffee', 'about')}>
            <svg className="coffee-filter" width="0" height="0" aria-hidden="true">
              <defs>
                {/* Remove the artwork's #0d0c22 background; its white and yellow foreground stays opaque. */}
                <filter id="coffee-artwork" colorInterpolationFilters="sRGB">
                  <feColorMatrix type="matrix" values="1 0 0 0 0  0 1 0 0 0  0 0 1 0 0  1.053719 0 0 -0.053719 0" />
                  <feComposite in2="SourceGraphic" operator="in" />
                </filter>
              </defs>
            </svg>
            <img src={coffeeButton} alt="Buy Me a Coffee" />
          </button>
        </Row>
        <Row label="CarPlay foundation">{link('livi', 'LIVI')} by f-io</Row>
        <Row label="CarPlay core">
          {link('diplay', 'DiPlay')} by shihabal3amri, on {link('xcertplay', 'xcertplay')} by shilapi
        </Row>
        <Row label="Maneuvers, APAC">LuKa, {link('rgi', 'mib2q-carplay-rgi')}</Row>
        <Row label="License">GPL-3.0 · {link('notices', 'Third-party notices')}</Row>
      </div>
      {/* Each group's header stays outside the .about block above: inside it, Fluent's card would lose its top edge. */}
      <Group title="Support" />
      <div className="about">
        <Row label="Get started">
          <button type="button" className="btn small" title="Go through the setup steps again" data-testid="app-show-guide"
            onClick={onShowGuide}>
            Show again
          </button>
        </Row>
        <Row label="Website">{link('website', 'chairplay.app', 'Guides, troubleshooting, and news')}</Row>
        <Row label="Community">
          {link('discussions', 'Discussions', 'Ask a question or share an idea')} ·{' '}
          {link('pull-requests', 'Pull requests', 'How to send a change')}
        </Row>
        <Row label="Report a problem">
          {link('issues', 'New issue on GitHub', 'Open a new issue on GitHub, with this build filled in')}
          <span className="copy-details">
            <CopyButton
              text={state.about.details}
              label="Copy details"
              title={t('about.copyDetails')}
              testId="app-copy-details"
            />
          </span>
        </Row>
        <Row label="Source">
          {link('source', 'github.com/NumberOneBot/ChairPlay')} ·{' '}
          {link('releases', 'Releases', 'Every version, with what changed')}
        </Row>
        <Row className="hint-row">
          <span className="hint">
            CarPlay, iPhone, AirPlay, and Siri are trademarks of Apple Inc. ChairPlay is not affiliated with Apple.
          </span>
        </Row>
      </div>
    </>
  )
}
