package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.UiServerSettings
import io.github.numberonebot.chairplay.config.uiServerSettings
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.Properties

/** The link scheme of a call notification's buttons; ChairPlay.exe started with such a link hands it on. */
internal const val LINK_SCHEME = "chairplay:"

/** The controls window's button [link] presses ("call.answer"), or null for a link that presses none. */
internal fun linkControl(link: String): String? {
    if (!link.startsWith(LINK_SCHEME)) return null
    return when (link.removePrefix(LINK_SCHEME).trim('/')) {
        "call/answer" -> "call.answer"
        "call/decline" -> "call.end"
        else -> null
    }
}

/**
 * Hands [link] to the ChairPlay running from [appDir], pressing and releasing its button through the local API.
 * A copy started by a link does only this and leaves the running one alone.
 */
internal fun openLink(link: String, appDir: Path): Boolean {
    val action = linkControl(link) ?: return false.also { log("link $link presses nothing") }
    // shortcut: reads ui.port from the settings; if the running copy took another port, the button cannot reach it.
    val settings = Properties().apply {
        appDir.resolve("settings.properties").takeIf(Files::isRegularFile)?.let { file -> Files.newBufferedReader(file).use(::load) }
    }
    val port = runCatching { settings.uiServerSettings().port }.getOrDefault(UiServerSettings.DEFAULT_PORT)
    val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
    return listOf(true, false).all { down ->
        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/control"))
            .header("Content-Type", "application/json").timeout(Duration.ofSeconds(3))
            .POST(HttpRequest.BodyPublishers.ofString("""{"action":"$action","down":$down}""")).build()
        runCatching { client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode() == 200 }
            .getOrElse { log("link $link not handed on: $it"); false }
    }.also { if (it) log("link $link pressed $action") }
}
