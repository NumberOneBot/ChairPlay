package io.github.numberonebot.chairplay.ui

/** The routes UiServer takes posts on; postRoute answers them, except those noted. */
internal val POST_ROUTES = setOf(
    "settings",
    "controls",
    "connect",
    "reconnect",
    "disconnect",
    "screen",
    "window",
    "control",
    "keyboard-focus",
    "tray-host",
    "key",
    "altscreen",
    "open",
    "altscreen-frame",
    "forget",
    "pair-iphone",
    "demo",
    "demo-speed",
    "volume",
    "directions",
    "input/capture",
    "input/capture/cancel",
    "windows-location",
    "check-updates",
    "gps-drive",
    "drive-mode",
    "track",
    "support",
    "screenshot",
    "firewall-rule",
    "setup-check",
    "window-size",
    // Answered by gpsPost.
    "gps-method",
    "gps-enabled",
    "usb-setup",
    // Answered by UiServer, which knows its own addresses.
    "open-in-browser",
)

/**
 * What a POST to /api/[route] with the JSON object [body] asks of [api], and the answer: its status and its JSON.
 * [route] is one of [POST_ROUTES].
 */
internal fun postRoute(api: UiApi, route: String, body: Map<*, *>): Pair<Int, Map<String, Any?>> {
    gpsPost(api, route, body)?.let { return it }
    val ok = 200 to mapOf<String, Any?>("ok" to true)
    fun fail(status: Int, error: String) = status to mapOf<String, Any?>("error" to error)
    fun done(success: Boolean, status: Int, error: String) = if (success) ok else fail(status, error)
    // A client's lease (ClientLease): its name, 1 to 80 characters, and whether it holds it ([held]'s field).
    fun lease(held: String, error: String, renew: (String, Boolean) -> Unit): Pair<Int, Map<String, Any?>> {
        val client = body["client"] as? String
        val holds = body[held] as? Boolean
        if (client == null || client.length !in 1..80 || holds == null) return fail(400, error)
        renew(client, holds)
        return ok
    }
    // A pedal or the wheel: a number, at rest when missing, null when it is something else.
    fun axis(key: String): Double? = when (val value = body[key]) {
        null -> 0.0
        is Number -> value.toDouble()
        else -> null
    }
    return when (route) {
        "settings", "controls" -> {
            val changes = body["changes"] as? Map<*, *>
            if (changes == null || changes.any { (key, value) -> key !is String || value !is String }) {
                return fail(400, "changes must be an object of strings")
            }
            @Suppress("UNCHECKED_CAST")
            val strings = changes as Map<String, String>
            // The profile the Input page shows, whose keys these are.
            val profile = body["profile"]
            if (profile != null && profile !is String) return fail(400, "profile must be a string")
            val result = if (route == "settings") api.saveSettings(strings) else api.saveControls(strings, profile as String?)
            if (result.errors.isNotEmpty()) 400 to mapOf("errors" to result.errors)
            else 200 to mapOf("saved" to result.applies.keys.toList().ifEmpty { strings.keys.toList() }, "applies" to result.applies)
        }
        "connect" -> when (val error = api.connect()) {
            null -> ok
            else -> fail(409, error)
        }
        "reconnect" -> {
            api.reconnect()
            ok
        }
        "disconnect" -> {
            api.disconnect()
            ok
        }
        "screen" -> {
            val screen = body["screen"] as? String ?: return fail(400, "screen missing")
            done(api.show(screen, body["page"] as? String), 409, "cannot show $screen now")
        }
        "window" -> {
            val name = body["name"] as? String
            val visible = body["visible"] as? Boolean
            if (name == null || visible == null) return fail(400, "name and visible missing")
            done(api.window(name, visible), 404, "no window $name")
        }
        "control" -> {
            val action = body["action"] as? String
            val down = body["down"] as? Boolean
            if (action == null || down == null) return fail(400, "action and down missing")
            done(api.control(action, down), 404, "no button $action")
        }
        "keyboard-focus" -> lease("focused", "invalid focus lease", api::keyboardFocus)
        "tray-host" -> lease("held", "invalid tray lease", api::trayHost)
        "key" -> {
            val name = body["name"] as? String
            val phase = body["phase"] as? String
            if (name == null || phase == null) return fail(400, "name and phase missing")
            done(api.key(name, phase, body["everything"] == true), 404, "$name does nothing here")
        }
        "altscreen" -> {
            val content = body["content"] as? String ?: return fail(400, "content missing")
            done(api.altscreenContent(content), 409, "cannot show $content on the AltScreen now")
        }
        "open" -> {
            val place = body["place"] as? String ?: return fail(400, "place missing")
            done(api.open(place, body["from"] as? String), 404, "cannot open $place")
        }
        "altscreen-frame" -> done(api.showAltscreenFrame(body["view"] as? String), 404, "no AltScreen")
        "forget" -> done(api.forget(), 409, "Nothing to forget")
        "pair-iphone" -> done(api.pairIphone(), 409, "The iPhone is asking already")
        "demo" -> done(api.demo(body["kind"] as? String), 409, "No such demo, or the AltScreen is off")
        "demo-speed" -> {
            val kmh = (body["kmh"] as? Number)?.toInt() ?: return fail(400, "send kmh as a number")
            done(api.demoSpeed(kmh), 409, "Another app sends its car's speed")
        }
        "volume" -> {
            val level = (body["level"] as? Number)?.toInt() ?: return fail(400, "send the level as a number")
            done(api.volume(level), 404, "no volume")
        }
        "directions" -> {
            val latitude = (body["latitude"] as? Number)?.toDouble()
            val longitude = (body["longitude"] as? Number)?.toDouble()
            if (latitude == null || longitude == null || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
                return fail(400, "send latitude and longitude in degrees")
            }
            done(api.directions(latitude, longitude), 409, "no iPhone is connected")
        }
        "input/capture" -> 200 to mapOf("name" to api.captureInput())
        "input/capture/cancel" -> {
            api.cancelCapture()
            ok
        }
        "windows-location" -> 200 to api.windowsLocation()
        "check-updates" -> done(
            api.checkUpdates(), 409, "Could not start the update check. Try again after closing any update dialog.",
        )
        "gps-drive" -> {
            val throttle = axis("throttle")
            val brake = axis("brake")
            val steer = axis("steer")
            if (throttle == null || brake == null || steer == null) {
                return fail(400, "throttle, brake and steer must be numbers")
            }
            done(api.gpsDrive(throttle, brake, steer), 409, "no GPS car")
        }
        "drive-mode" -> {
            val on = body["on"] as? Boolean ?: return fail(400, "on missing")
            done(api.driveMode(on), 409, "the GPS is off")
        }
        "track" -> {
            val action = body["action"] as? String ?: return fail(400, "action missing")
            done(api.track(action), 409, "no such action, or no recording loaded")
        }
        "support" -> done(api.support(body["action"] as? String ?: ""), 400, "action must be done or later")
        "screenshot" -> done(api.screenshot(), 409, "no screens")
        "firewall-rule" -> done(api.addFirewallRule(), 409, "The rule was not added")
        "setup-check" -> {
            api.checkSetup()
            ok
        }
        "window-size" -> {
            val window = body["window"] as? String ?: "main"
            if (body["actual"] != true) return fail(400, "actual missing")
            done(api.actualSize(window), 404, "no $window window")
        }
        else -> fail(404, "no such API")
    }
}
