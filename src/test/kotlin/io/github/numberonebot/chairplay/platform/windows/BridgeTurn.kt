package io.github.numberonebot.chairplay.platform.windows

import org.junit.rules.ExternalResource

/**
 * One class at a time on the bridge's shared names.
 *
 * Gradle runs test classes in several JVMs, and all of them publish under the same names
 * (CHAIRPLAY_BRIDGE_NAMESPACE, build.gradle.kts). Every class that opens the bridge holds this as its class rule.
 */
internal class BridgeTurn : ExternalResource() {
    private var held: NamedMutex? = null

    override fun before() {
        held = checkNotNull(NamedMutex.claim("Local\\ChairPlay.Bridge.test-turn", 60_000)) { "another test class holds the bridge" }
    }

    override fun after() {
        held?.close()
    }
}
