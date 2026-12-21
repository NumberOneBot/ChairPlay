package io.github.numberonebot.chairplay.update

import io.github.numberonebot.chairplay.platform.Platforms
import java.io.Closeable
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

internal sealed interface UpdateResult {
    /** [latest] is newer than this build: version [current], or a development build from a commit of [built]. */
    data class Available(val current: String?, val latest: String, val built: LocalDate? = null) : UpdateResult
    data object Current : UpdateResult
    data object Failed : UpdateResult
    data object Development : UpdateResult
}

/**
 * [stored] (updates.latest, the release the last check found) while it is newer than this build; else null.
 *
 * A release build compares with its version, [installed]. A development build has none, so a release counts as
 * newer when it was [published] after the day of the build's commit, [built]. Anything not a version or a day is null.
 */
internal fun newerRelease(stored: String?, installed: String?, published: String? = null, built: String? = null): String? {
    val found = stored?.trim()?.ifEmpty { null } ?: return null
    return runCatching {
        found.takeIf {
            if (installed != null) ReleaseVersion.parse(it) > ReleaseVersion.parse(installed)
            else published != null && built != null && LocalDate.parse(published.trim()) > LocalDate.parse(built.trim())
        }
    }.getOrNull()
}

/** The latest stable release's page, through the site, which counts the click and sends the browser on to GitHub. */
internal const val LATEST_RELEASE_PAGE = "https://chairplay.app/api/go/chairplay-release"

/** The site's count of installs that saw a release in the app: once per release, told by its tags. */
internal const val RELEASE_SEEN = "https://chairplay.app/api/go/chairplay-seen"

/** One release's page, by its tag. */
internal fun releasePage(version: String) = "https://github.com/NumberOneBot/ChairPlay/releases/tag/v$version"

/** Buy Me a Coffee through the site, which counts the click by its tags and sends the browser on. */
internal const val BUY_ME_A_COFFEE_PAGE = "https://chairplay.app/api/go/bmc"

/**
 * One of the project's own pages, [url], tagged with where in the app it opened ([campaign]), the build
 * ([version], "dev" without one), and the [release] it offers, if any. GitHub ignores the tags; the site's /api/go/ counts them.
 */
internal fun tagged(url: String, campaign: String, version: String?, release: String? = null): String =
    url + (if ('?' in url) "&" else "?") + "utm_source=chairplay&utm_medium=app&utm_campaign=$campaign&utm_content=${version ?: "dev"}" +
        (release?.let { "&utm_term=$it" } ?: "")

/**
 * Runs one update check or dialog at a time.
 *
 * Each check that reaches GitHub tells [remember] the release it found, so About can offer it after the dialog closes.
 * The start check is quiet unless an update exists; Check now always reports its result.
 * A build without a version ([current] null) counts a release published after its commit's day, [built], as newer.
 * Without that day it has nothing to compare, and asks nothing.
 *
 * A versioned build tells [seen] of a newer release once: while it differs from the one found before, [known].
 */
internal class UpdateChecks(
    private val current: String?,
    private val built: LocalDate? = null,
    private val lookup: () -> Release? = ReleaseClient()::latest,
    private val show: (UpdateResult) -> Boolean = Platforms.current::updateDialog,
    private val openReleases: (String?) -> Unit = { release ->
        ProcessBuilder(Platforms.current.shell.openCommand(tagged(LATEST_RELEASE_PAGE, "update-dialog", current, release))).start()
    },
    private val remember: (Release) -> Unit = {},
    private val known: () -> String? = { null },
    /** Called with the release and whether Check now found it; null tells the site on a thread of its own. */
    seen: ((String, Boolean) -> Unit)? = null,
    private val log: (String) -> Unit,
) : Closeable {
    private val seen: (String, Boolean) -> Unit = seen ?: { release, manual ->
        thread(name = "update-seen", isDaemon = true) {
            runCatching { ReleaseClient().tell(tagged(RELEASE_SEEN, if (manual) "check-now" else "startup", current, release)) }
                .onFailure { log("Could not count the release seen: $it") }
        }
    }
    private val busy = AtomicBoolean()
    private val started = AtomicBoolean()
    private val closed = AtomicBoolean()
    private var startup: Thread? = null

    fun start(enabled: Boolean) {
        if (enabled && !closed.get() && started.compareAndSet(false, true)) {
            startup = thread(name = "update-check", isDaemon = true) { check(manual = false) }
        }
    }

    /** Called on the HTTP worker for Check now, or the startup worker, never the window's event loop. */
    fun check(manual: Boolean = true): Boolean {
        if (closed.get() || !busy.compareAndSet(false, true)) return false
        try {
            // Read before the lookup, which remembers what it finds.
            val before = runCatching(known).getOrNull()
            val result = try {
                if (current == null && built == null) UpdateResult.Development else outcome(lookup())
            } catch (error: Exception) {
                if (error is InterruptedException) Thread.currentThread().interrupt()
                log("Update check failed: $error")
                UpdateResult.Failed
            }
            if (result is UpdateResult.Available && current != null && result.latest != before) {
                runCatching { seen(result.latest, manual) }.onFailure { log("Could not count the release seen: $it") }
            }
            if (!closed.get() && (manual || result is UpdateResult.Available)) {
                if (show(result) && !closed.get()) openReleases((result as? UpdateResult.Available)?.latest)
            }
            return true
        } catch (error: Exception) {
            log("Could not show update result or open releases: $error")
            return false
        } finally {
            busy.set(false)
        }
    }

    /** What the release found, if any, is to this build; it is kept whatever it is. */
    private fun outcome(latest: Release?): UpdateResult {
        if (latest != null) runCatching { remember(latest) }.onFailure { log("Could not keep the release found: $it") }
        val newer = latest != null && if (current != null) latest.version > ReleaseVersion.parse(current)
            else latest.published != null && built != null && latest.published > built
        return when {
            newer -> UpdateResult.Available(current, latest!!.version.toString(), built.takeIf { current == null })
            current != null -> UpdateResult.Current
            else -> UpdateResult.Development
        }
    }

    override fun close() {
        closed.set(true)
        startup?.interrupt()
    }
}
