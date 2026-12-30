package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.Applies
import io.github.numberonebot.chairplay.config.CONTROLS_TINT
import io.github.numberonebot.chairplay.config.EditableSettings
import io.github.numberonebot.chairplay.config.GpsOwnedSettings
import io.github.numberonebot.chairplay.config.SettingsFile
import io.github.numberonebot.chairplay.config.accentOf
import io.github.numberonebot.chairplay.config.skinOf
import io.github.numberonebot.chairplay.config.themeOf
import io.github.numberonebot.chairplay.config.tintOf
import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.ControlsFile
import io.github.numberonebot.chairplay.input.ControlsSave
import io.github.numberonebot.chairplay.input.WheelAction
import java.time.LocalDate

/** The release the last update check found, and the day it was published, kept in settings.properties by the app. */
internal const val LATEST_RELEASE = "updates.latest"
internal const val LATEST_RELEASE_DATE = "updates.latest.date"

/**
 * The settings as the pages read and save them, with when each change applies.
 *
 * It holds settings.properties ([settings]), the sound devices ([audioDevices]) and input.properties ([bindings]).
 * The stored Wi-Fi password never leaves: the page and the log learn only whether it is set.
 * A save, and each connection's read of the settings ([connected]), tell the [model] what waits for a reconnect
 * or restart. A save also tells [onSaved] what changed, [onBindings] the bindings to apply, and the pages ([changed]).
 * A saved Wi-Fi network [connects] when the controller says the first one should.
 */
internal class UiSettings(
    private val settings: SettingsFile,
    private val model: UiModel,
    private val setup: SetupInfo,
    private val log: (String) -> Unit,
    private val audioDevices: () -> AudioDeviceNames,
    private val bindings: ControlsFile?,
    private val onBindings: (ControlsConfig) -> Unit,
    private val onSaved: (Map<String, String>) -> Unit,
    private val connects: () -> Boolean,
    private val connect: () -> Unit,
    private val changed: () -> Unit,
    /** The GPS method the coordinator has in force, read without its lock (a save runs under it); null without one. */
    private val gpsApplied: () -> String? = { null },
    /** The joysticks present now, GUID to name, for the Keyboard page (the poller supplies them). */
    private val devices: () -> Map<String, String> = { emptyMap() },
) {
    /** The settings as the app started with them, against which a change waits for the next start. */
    private val startup: Map<String, String> = settings.read()

    /** The settings as the start read them and each save left them, for the state, which is built on every change. */
    @Volatile
    var values: Map<String, String> = startup
        private set

    /**
     * The pages' colors from [values], which apply at once: ui.accent, ui.tint, ui.skin, and Fluent's ui.theme.
     *
     * A ui.tint no palette has reads as black. The controls window stays black unless ui.tint.controls,
     * a hand edit, is true.
     */
    fun appearance(): Array<Pair<String, Any?>> {
        val tint = tintOf(values["ui.tint"])
        return arrayOf(
            "accent" to accentOf(values["ui.accent"]),
            "tint" to tint,
            "skin" to skinOf(values["ui.skin"]),
            "theme" to themeOf(values["ui.theme"]),
            "controlsTint" to if (values["ui.tint.controls"]?.trim() == "true") tint else CONTROLS_TINT,
        )
    }

    /** The settings the connection under way, or the last one, was made with; null before a bring-up read them. */
    private var connection: Map<String, String>? = null

    /** Keeps [connection] and what the model is told waits in step, as a save and a bring-up's reading may meet. */
    private val pendingLock = Any()

    /** Moves on with each settings save, for the state's settingsVersion, so an open page re-reads what it does not stream. */
    @Volatile
    var version = 0L
        private set

    fun savedPassphrase(): String? = settings.read()[PASSPHRASE]?.ifEmpty { null }

    fun settings(): Map<String, Any?> {
        val values = settings.read()
        return linkedMapOf(
            "values" to EditableSettings.keys.filter { it != PASSPHRASE }.associateWith { EditableSettings.shown(it, values[it].orEmpty()) },
            "passphraseSet" to !values[PASSPHRASE].isNullOrEmpty(),
            "applies" to EditableSettings.keys.associateWith { appliesName(EditableSettings.applies(it)) },
            "display" to mapOf("width" to setup.displayWidth, "height" to setup.displayHeight),
            "audio" to audio,
        )
    }

    /** The sound devices, listed once, as the first page reads the settings: Java Sound and Windows are slow to ask. */
    private val audio: Map<String, Any?> by lazy {
        val devices = runCatching { audioDevices() }.getOrElse { AudioDeviceNames(emptyList(), emptyList()) }
        mapOf(
            "outputs" to devices.outputs,
            "inputs" to devices.inputs,
            "defaultOutput" to devices.defaultOutput,
            "defaultInput" to devices.defaultInput,
        )
    }

    /** Saves [changes]; only the GPS output's coordinator ([owned]) may change [GpsOwnedSettings.keys]. */
    fun save(changes: Map<String, String>, owned: Boolean = false): SaveResult {
        val normalized = changes.mapValues { (key, value) -> normalize(key, value) }
        val saved = synchronized(this) {
            val current = settings.read()
            val gps = normalized.filterKeys { it in GpsOwnedSettings.keys }
            val errors = EditableSettings.validate(normalized - gps.keys, current) + gps.mapNotNull { (key, value) ->
                (if (owned) GpsOwnedSettings.check(key, value) else GpsOwnedSettings.REFUSED)?.let { key to it }
            }
            if (errors.isNotEmpty()) return SaveResult(errors, emptyMap())
            settings.write(normalized)
            values = settings.read()
            normalized.filter { (key, value) -> current[key] != value }
        }
        val applies = normalized.keys.associateWith { if (it in EditableSettings.keys) appliesName(EditableSettings.applies(it)) else "now" }
        if (saved.isNotEmpty()) log("settings saved: ${saved.keys.joinToString()}")
        saved["ui.autoshow"]?.let { model.setAutoshow(it == "true") }
        setup.game.saved(saved)
        if (saved.isNotEmpty()) onSaved(saved)
        updatePending()
        val now = values
        // While Get started is open it owns the first Connect: a network saved before its password must not start
        // a bring-up without one.
        if (!now["wifi.ssid"].isNullOrBlank() && model.wifiSaved() && connects()) {
            log("Wi-Fi network set; connecting")
            connect()
        }
        version++
        changed()
        return SaveResult(emptyMap(), applies)
    }

    /**
     * Stores updates.latest, the release the last update check found; the app writes it, the page never edits it.
     * The About page offers it while it is newer than this build.
     */
    fun rememberLatest(version: String, published: LocalDate?) {
        val found = mapOf(LATEST_RELEASE to version, LATEST_RELEASE_DATE to published?.toString().orEmpty())
        synchronized(this) {
            if (found.all { (key, value) -> values[key].orEmpty() == value }) return
            settings.write(found)
            values = settings.read()
        }
        changed()
    }

    /** The method in force when the marks were last worked out, so a change of it alone works them out again. */
    @Volatile
    private var appliedSeen: String? = null

    /** The GPS output changed: when the coordinator put another method in force, what waits is worked out again. */
    fun gpsChanged() {
        if (gpsApplied() != appliedSeen) updatePending()
    }

    /** A bring-up read [values]: its connection runs with them, so a change saved since waits for the next one. */
    fun connected(values: Map<String, String>) {
        synchronized(pendingLock) {
            connection = values
            updatePending()
        }
    }

    /**
     * Works out what waits, from the settings file as it is now.
     *
     * A restart key waits while it differs from the start's value. While a connection runs, a reconnect key waits
     * while it differs from the value the connection was made with. A value set back waits no more.
     */
    private fun updatePending() = synchronized(pendingLock) {
        appliedSeen = gpsApplied()
        val now = settings.read()
        fun differs(key: String, from: Map<String, String>) = normalize(key, now[key].orEmpty()) != normalize(key, from[key].orEmpty())
        val phase = model.state.phase
        val made = connection?.takeIf { phase != Phase.SETUP && phase != Phase.IDLE }
        val restart = EditableSettings.keys.filter { EditableSettings.applies(it) == Applies.RESTART && differs(it, startup) }
        val reconnect = made?.let { EditableSettings.keys.filter { key -> EditableSettings.applies(key) == Applies.RECONNECT && differs(key, it) } }
        model.pending((reconnect.orEmpty() + made?.let { gpsPending(now, it) }.orEmpty()).toSet(), restart.toSet())
    }

    /**
     * The GPS output's own keys that wait for the next connection:
     *  - gps.method, while the chosen method is not the one in force. The coordinator keeps a sending method until
     *    the next connection, and applies one chosen with the switch off at once. Without it, the connection's counts.
     *  - gps.enabled, when the switch changed since a connection made with CarPlay's method; USB's acts at once.
     */
    private fun gpsPending(now: Map<String, String>, made: Map<String, String>): List<String> {
        fun method(values: Map<String, String>) = values["gps.method"]?.trim()?.lowercase()?.ifEmpty { null } ?: "carplay"
        fun enabled(values: Map<String, String>) = values["gps.enabled"]?.trim() == "true"
        val inForce = appliedSeen ?: method(made)
        return listOfNotNull(
            "gps.method".takeIf { method(now) != inForce },
            "gps.enabled".takeIf { enabled(now) != enabled(made) && method(made) == "carplay" },
        )
    }

    /**
     * The Keyboard page's bindings; null when the app has none to change.
     *
     * Each action's keys, defaults, fixed keys and why, and whether it takes only an axis.
     * Also the wheel and repeat settings, as input.properties names them.
     * While another app holds a profile, the page may name another [profile] to show.
     */
    fun controls(profile: String? = null): Map<String, Any?>? {
        val config = bindings?.read(profile) ?: return null
        return linkedMapOf(
            "actions" to ControlAction.entries.associate { action ->
                action.key to mapOf(
                    "keys" to config.keys(action),
                    "defaults" to action.defaults.split(',').map(String::trim).filter(String::isNotEmpty),
                    "fixed" to config.fixedKeys(action),
                    "analog" to action.analog,
                ) + listOfNotNull(config.fixedReason(action)?.let { "fixedReason" to it.replaceFirstChar(Char::uppercase) })
            },
            "devices" to devices(),
            "profiles" to (bindings?.profiles() ?: emptyList()),
            "profile" to config.profile,
            "held" to bindings?.held().orEmpty(),
            "settings" to linkedMapOf(
                "global.enabled" to config.globalEnabled.toString(),
                "global.joysticks" to config.globalJoysticks.toString(),
                ControlsConfig.SCREEN_LOCK to config.screenLock.toString(),
                "wheel.action" to if (config.wheel == WheelAction.NONE) "none" else "knob",
                "wheel.invert" to config.wheelInvert.toString(),
                "wheel.notches.per.step" to config.notchesPerStep.toString(),
            ),
        )
    }

    /** Saves the keys to [profile], the one in force without it. The controls window's buttons then show their first keys. */
    fun saveControls(changes: Map<String, String>, profile: String? = null): SaveResult {
        val file = bindings ?: return SaveResult(changes.keys.associateWith { "The app has no key bindings to change" }, emptyMap())
        // The page's profile actions come as saves of their own keys.
        val result = when {
            "profile.copy" in changes -> file.copy(changes.getValue("profile.copy"))
            "profile.rename" in changes -> file.rename(changes.getValue("profile.rename"), changes["profile.to"].orEmpty())
            "profile.delete" in changes -> file.delete(changes.getValue("profile.delete"))
            else -> file.save(changes, profile)
        }
        return when (result) {
            is ControlsSave.Refused -> SaveResult(mapOf(result.key to result.message), emptyMap())
            is ControlsSave.Saved -> {
                onBindings(result.config)
                log("key bindings saved: ${result.changes.keys.joinToString()}")
                changed()
                SaveResult(emptyMap(), result.changes.keys.associateWith { "now" })
            }
        }
    }

    private fun normalize(key: String, value: String): String = when (key) {
        // A network name and a password are taken as typed: spaces may belong to them.
        "wifi.ssid", PASSPHRASE -> value
        else -> EditableSettings.normalized(key, value)
    }

    private fun appliesName(applies: Applies) = applies.name.lowercase()

    private companion object {
        const val PASSPHRASE = "wifi.passphrase"
    }
}
