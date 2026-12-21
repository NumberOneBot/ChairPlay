package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.gps.DeveloperToolsStore
import io.github.numberonebot.chairplay.platform.DesktopShell
import io.github.numberonebot.chairplay.platform.Platforms
import io.github.numberonebot.chairplay.update.BUY_ME_A_COFFEE_PAGE
import io.github.numberonebot.chairplay.update.LATEST_RELEASE_PAGE
import io.github.numberonebot.chairplay.update.tagged
import java.net.URLEncoder
import java.nio.file.Files

/**
 * Opens the system pages, folders and web pages the screens link to, by the name the page gives.
 *
 * Each goes through [launch]:
 *  - Bluetooth, Wi-Fi and location in the system settings;
 *  - the firewall in the system's security page, or its console with the rules;
 *  - the MFi, logs and screenshots folders, made first if missing;
 *  - the Application page's links: the project's GitHub pages (a new issue gets [details]), DiPlay's, xcertplay's,
 *    LIVI's and the HUD renderer's;
 *  - the third-party notices beside the app ([setup]), in the system's text editor, as the file has no extension.
 * [about] and [systemVersion] name the build in a report.
 */
internal class UiPlaces(
    private val setup: SetupInfo,
    private val launch: (List<String>) -> Unit,
    private val log: (String) -> Unit,
    private val about: BuildInfo,
    private val systemVersion: () -> String,
    private val shell: DesktopShell = Platforms.current.shell,
    /** The release the last update check found (updates.latest), which the latest release's link names. */
    private val latest: () -> String? = { null },
) {
    /**
     * Opens [place]; false for a name the app does not know, or when the system did not start it.
     *
     * Each but the notices goes through the shell's command, which hands it on. A settings address opens its page,
     * a web address the browser, and the console asks for the administrator's consent it needs.
     */
    fun open(place: String, from: String? = null): Boolean {
        if (place !in PLACES) return false
        // The project's own pages say where the page opened them ([from], "app" for none or an odd one) and the build.
        val campaign = from?.takeIf { it.matches(Regex("[a-z-]{1,40}")) } ?: "app"
        return runCatching {
            if (place == "notices") launch(shell.textFileCommand(setup.settingsFile.resolveSibling("THIRD_PARTY_NOTICES")))
            else launch(shell.openCommand(target(place).let {
                if (place !in OURS) it
                else tagged(it, campaign, about.version, latest().takeIf { place == "latest-release" }?.trim()?.ifEmpty { null })
            }))
        }
            .onFailure { log("could not open $place: $it") }
            .isSuccess
    }

    private fun target(place: String): String = when (place) {
        in SYSTEM_PLACES -> shell.systemPage(SYSTEM_PLACES.getValue(place)) ?: error("this system has no $place page")
        "issues" -> "$PROJECT/issues/new?body=" +
            URLEncoder.encode("What happened, and what you expected:\n\n\n---\n$details", Charsets.UTF_8).replace("+", "%20")
        "discussions" -> "$PROJECT/discussions"
        "pull-requests" -> "$PROJECT/pulls"
        "author" -> "https://github.com/NumberOneBot"
        "buy-me-a-coffee" -> BUY_ME_A_COFFEE_PAGE
        "source" -> PROJECT
        "website" -> "https://chairplay.app/"
        "releases" -> "$PROJECT/releases"
        "latest-release" -> LATEST_RELEASE_PAGE
        "diplay" -> "https://github.com/shihabal3amri/DiPlay"
        "xcertplay" -> "https://github.com/shilapi/xcertplay"
        "livi" -> "https://github.com/f-io/LIVI"
        "rgi" -> "https://github.com/luka-dev/mib2q-carplay-rgi"
        "apple-devices" -> "https://apps.microsoft.com/detail/9NP83LWLPZ9K"
        "logs", "screenshots" -> Files.createDirectories(setup.settingsFile.resolveSibling(place)).toString()
        "developer-tools" -> Files.createDirectories(developerTools).toString()
        else -> Files.createDirectories(setup.mfiDirectory).toString()
    }

    /**
     * The logs and screenshots folders' sizes in bytes, subfolders included.
     * A missing folder is 0 and stays unmade; a file deleted while counting counts nothing.
     */
    fun folderSizes(): Map<String, Long> = listOf("logs", "screenshots").associateWith { size(setup.settingsFile.resolveSibling(it)) } +
        // Developer tools only once a package is published in the store (its manifest is written last).
        (if (published()) mapOf("developerTools" to size(developerTools)) else emptyMap())

    // The USB GPS developer tools' store: cache/developer-tools beside the settings, as the helper uses it.
    private val developerTools get() = DeveloperToolsStore.root(setup.settingsFile.parent)

    private fun published(): Boolean = runCatching {
        Files.list(developerTools).use { folders -> folders.anyMatch { Files.isRegularFile(it.resolve(DeveloperToolsStore.MANIFEST)) } }
    }.getOrDefault(false)

    // Links are not followed: a size never counts what lies outside the folder.
    private fun size(folder: java.nio.file.Path): Long = if (!Files.isDirectory(folder)) 0L else runCatching {
        Files.walk(folder).use { files ->
            files.filter(Files::isRegularFile).mapToLong { file -> runCatching { Files.size(file) }.getOrDefault(0L) }.sum()
        }
    }.getOrDefault(0L)

    /**
     * What a report needs to say which ChairPlay it is about: the release version (or a development build) and its commit,
     * the DiPlay core, and Windows; no setting. Made once: none of them changes while the app runs.
     */
    val details: String by lazy {
        val core = "DiPlay core ${about.core?.let { "${it.id} (${it.date})" } ?: "not recorded"}"
        val windows = runCatching(systemVersion).getOrDefault("Windows")
        "${about.startLine()}\n$core\n$windows"
    }

    /** The Application page's build and help part of the state ([BuildInfo.toPage]), made once with [details]. */
    val aboutPage: Map<String, Any?> by lazy { about.toPage(details) }

    private companion object {
        /** The names the page may give ([open]). */
        val PLACES = listOf(
            "bluetooth", "wifi", "firewall", "firewall-rules", "mfi-folder", "location",
            "issues", "discussions", "pull-requests", "author", "source", "website", "releases", "latest-release",
            "notices", "diplay", "xcertplay", "livi", "rgi",
            "logs", "screenshots", "buy-me-a-coffee", "developer-tools", "apple-devices", "apple-devices-app",
        )

        /** The project's own pages, which [open] tags. */
        val OURS = setOf("issues", "discussions", "pull-requests", "author", "buy-me-a-coffee", "source", "website", "releases", "latest-release")

        /** The project's home on GitHub. */
        const val PROJECT = "https://github.com/NumberOneBot/ChairPlay"
    }
}
