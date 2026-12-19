package io.github.numberonebot.chairplay.platform.windows

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The name of the rules [firewallHint] adds, distinct from the program's name.
 *
 * Windows' first-run prompt names its rules after the program ("ChairPlay" for the packaged exe).
 * Cancel there creates a block rule, and allowing only private networks does nothing on a public one.
 * A check by the program's name would find Windows' rule and stay silent exactly when the iPhone cannot connect.
 */
internal const val FIREWALL_RULE = "ChairPlay CarPlay inbound"

/**
 * What the firewall does to the iPhone.
 *
 * [blocking] lists the program's enabled inbound block rules with their profiles.
 * [off] means the firewall is off for the PC's networks, which lets the iPhone in without any rule.
 * [uiPortMissing] means our rule lets the iPhone in but not ui.network's port; [allowRule] is then false.
 */
internal data class FirewallState(
    val allowRule: Boolean,
    val blocking: List<String>,
    val off: Boolean = false,
    val uiPortMissing: Boolean = false,
)

/** The firewall profiles as Windows Firewall's API numbers them (NET_FW_PROFILE_TYPE2), each a bit. */
internal const val DOMAIN = 1
internal const val PRIVATE = 2
internal const val PUBLIC = 4
/** A rule for every profile (NET_FW_PROFILE2_ALL). */
internal const val ALL_PROFILES = 0x7FFFFFFF
private const val EVERY_PROFILE = DOMAIN or PRIVATE or PUBLIC

/** A rule's protocol as Windows Firewall's API numbers it (NET_FW_IP_PROTOCOL): TCP, or any. */
internal const val TCP = 6
internal const val ANY_PROTOCOL = 256

/**
 * One rule as the API reports it; [name] is what Windows shows.
 *
 * [program] is the path it filters on, if any, with variables expanded.
 * [storedProgram] is that path as written in the rule, which netsh matches.
 * [localPorts] is `*`, or numbers and ranges such as `7000-7010,49152-65535`.
 */
internal data class FirewallRule(
    val name: String,
    val enabled: Boolean,
    val inbound: Boolean,
    val allow: Boolean,
    val profiles: Int,
    val program: String?,
    val storedProgram: String? = program,
    val protocol: Int = ANY_PROTOCOL,
    val localPorts: String = "*",
)

/**
 * The netsh commands that let the iPhone through Windows Firewall, one per line.
 *
 * The firewall drops unsolicited inbound connections, so the iPhone would see the receiver but never reach it.
 * The rules open these ports:
 *  - the control [port] and the ten above it, where AirPlayPortSelector falls back when 7000 is taken;
 *  - 49152-65535, Windows' dynamic range, where the event, data and media streams bind;
 *  - UDP 5353, where JmDNS answers the iPhone's mDNS queries;
 *  - with [uiPort] (ui.network on), the settings' port.
 * A free port taken instead of [uiPort] lands in 49152-65535, which is open already.
 */
internal fun firewallHint(port: Int, programPath: String, uiPort: Int? = null): String {
    val rule = "netsh advfirewall firewall add rule name=\"$FIREWALL_RULE\" dir=in action=allow program=\"$programPath\""
    return "$rule protocol=TCP localport=$port-${port + 10},49152-65535\n" +
        "$rule protocol=UDP localport=49152-65535\n" +
        "$rule protocol=UDP localport=5353" +
        (uiPort?.let { "\n$rule protocol=TCP localport=$it" } ?: "")
}

/** Whether [localPorts], as [FirewallRule] has them, let in [port]: `*`, the number, or a range holding it. */
internal fun portsCover(localPorts: String, port: Int): Boolean = localPorts.split(',').map(String::trim).any { part ->
    val range = part.split('-').map { it.toIntOrNull() }
    part == "*" || when (range.size) {
        1 -> range[0] == port
        2 -> range[0] != null && range[1] != null && port in range[0]!!..range[1]!!
        else -> false
    }
}

/**
 * Reads the rules, or null when they cannot be read; changing them needs consent ([addFirewallRules]).
 *
 * Windows Firewall's own API answers in numbers in every display language; netsh's listing is translated.
 */
internal fun readFirewall(program: String, uiPort: Int? = null): FirewallState? =
    WindowsFirewallApi.read()?.let { firewallState(it.rules, program, it.enabledProfiles, it.connectedProfiles, uiPort) }

/**
 * What [rules] mean for [program].
 *
 * [enabledProfiles] have the firewall on; [connectedProfiles] are the PC's networks' (none: every profile applies).
 * Our rule counts only for this exe; one for a moved folder or another install lets nothing in here.
 * Paths compare ignoring case, as Windows does.
 * With [uiPort] (ui.network on), our rule counts only if one of ours also opens that TCP port.
 */
internal fun firewallState(
    rules: List<FirewallRule>,
    program: String,
    enabledProfiles: Int,
    connectedProfiles: Int,
    uiPort: Int? = null,
): FirewallState {
    val forProgram = { rule: FirewallRule -> rule.program.equals(program, ignoreCase = true) }
    val ours = rules.filter { it.name == FIREWALL_RULE && it.enabled && it.inbound && it.allow && forProgram(it) }
    val opensUi = uiPort == null ||
        ours.any { (it.protocol == TCP || it.protocol == ANY_PROTOCOL) && portsCover(it.localPorts, uiPort) }
    val allow = ours.isNotEmpty() && opensUi
    val blocking = rules.filter { it.enabled && it.inbound && !it.allow && forProgram(it) }
        .map { "\"${it.name}\" (profiles ${profileNames(it.profiles)})" }
    val applying = (connectedProfiles and EVERY_PROFILE).takeIf { it != 0 } ?: EVERY_PROFILE
    return FirewallState(allow, blocking, off = applying and enabledProfiles == 0, uiPortMissing = ours.isNotEmpty() && !opensUi)
}

private fun profileNames(profiles: Int): String =
    if (profiles and EVERY_PROFILE == EVERY_PROFILE) "Any"
    else listOf(DOMAIN to "Domain", PRIVATE to "Private", PUBLIC to "Public")
        .filter { (bit, _) -> profiles and bit != 0 }.joinToString(", ") { it.second }

/**
 * The netsh commands that delete our rules for an exe that is gone, one per exe.
 *
 * Such an exe was moved or uninstalled. A rule for an exe that [exists], another copy's, stays.
 */
internal fun staleRuleCommands(rules: List<FirewallRule>, exists: (String) -> Boolean): List<String> =
    rules.filter { it.name == FIREWALL_RULE && it.program != null && it.storedProgram != null && !exists(it.program) }
        .distinctBy { it.storedProgram!!.lowercase() }
        .map { "netsh advfirewall firewall delete rule name=\"$FIREWALL_RULE\" program=\"${it.storedProgram}\"" }

/**
 * Runs [commands] ([firewallHint]'s lines) in one elevated netsh, so Windows asks for consent once.
 *
 * It then deletes our rules for exes that are gone ([staleRuleCommands]). Those come last, as netsh stops at the
 * first failed command and this exe's rule matters more.
 * True when every command succeeded. False when consent is refused, a command fails, or five minutes pass,
 * as with a prompt left open.
 * The script stays locked while netsh runs ([withLockedFile]), so what the administrator consented to is what runs.
 */
internal fun addFirewallRules(commands: String): Boolean = try {
    val stale = WindowsFirewallApi.read()?.rules.orEmpty().let { rules -> staleRuleCommands(rules) { File(it).isFile } }
    // netsh reads its script as UTF-8 without a byte-order mark, so a path with any user name survives.
    withLockedFile(netshScript((listOf(commands) + stale).joinToString("\n"))) { script ->
        val netsh = System.getenv("SystemRoot").orEmpty().ifEmpty { "C:\\Windows" } + "\\System32\\netsh.exe"
        runElevated(netsh, "-f \"$script\"", TimeUnit.MINUTES.toMillis(5)) == 0
    }
} catch (_: Exception) {
    false
}

/**
 * [commands] as a netsh script: the same commands without the "netsh" that starts each. Only firewall rule commands
 * pass, as it runs as the administrator.
 */
internal fun netshScript(commands: String): String =
    commands.lines().map(String::trim).filter(String::isNotEmpty)
        .map { it.removePrefix("netsh").trim() }
        .onEach { require(it.startsWith("advfirewall firewall add rule ") || it.startsWith("advfirewall firewall delete rule ")) { it } }
        .joinToString("\r\n")
