package io.github.numberonebot.chairplay.session

import com.shilapi.xcertplay.airplay.AirPlayConfig
import com.shilapi.xcertplay.airplay.AirPlayIdentity
import com.shilapi.xcertplay.airplay.AirPlayMediaHandler
import com.shilapi.xcertplay.airplay.CarPlayMediaEngine
import com.shilapi.xcertplay.airplay.MediaSink
import com.shilapi.xcertplay.iap2.session.Iap2Session
import com.shilapi.xcertplay.iap2.wire.Iap2Frame
import com.shilapi.xcertplay.mfi.Iap2MfiAuthenticationClient
import com.shilapi.xcertplay.mfi.LocalMfiAuthenticationClient
import com.shilapi.xcertplay.mfi.MfiAuthenticator
import com.shilapi.xcertplay.network.WirelessHotspotManager
import com.shilapi.xcertplay.transport.BlockingDuplexByteStream
import com.shilapi.xcertplay.transport.Iap2IdentificationConfig
import com.shilapi.xcertplay.transport.Iap2LocationProvider
import com.shilapi.xcertplay.transport.Iap2WirelessCarPlayEndpoint
import com.shilapi.xcertplay.transport.Iap2WirelessControlClient
import com.shilapi.xcertplay.transport.Iap2WirelessControlResult
import io.github.numberonebot.chairplay.bluetooth.selectIphone
import io.github.numberonebot.chairplay.bluetooth.toDuplexStream
import io.github.numberonebot.chairplay.carplay.DataSubscriptions
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.discovery.DesktopBonjour
import io.github.numberonebot.chairplay.mfi.DemoMfiBundle
import io.github.numberonebot.chairplay.network.DesktopNetwork
import io.github.numberonebot.chairplay.platform.Bluetooth
import io.github.numberonebot.chairplay.platform.Platforms
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.UUID

internal val IAP2_IPHONE_UUID: UUID = UUID.fromString("00000000-deca-fade-deca-deafdecacafe")

/** Iap2Session's own default for a send. */
private const val SUBSCRIPTION_SEND_TIMEOUT_MILLIS = 5_000L

/** What a bring-up takes from the PC's radios and the iPhone; tests substitute fakes. */
internal interface WirelessParts {
    val mfi: MfiAuthenticator?
    /** The network the bring-up's reading of the settings ([now]) names. */
    fun network(now: DesktopConfig): WirelessHotspotManager
    fun radioAddress(): String
    fun media(sink: MediaSink, microphoneEnabled: Boolean): AirPlayMediaHandler
    /** Returns the started advertisement. */
    fun advertise(config: AirPlayConfig, identity: AirPlayIdentity, addresses: List<InetAddress>): Closeable
    fun connectIphone(): BlockingDuplexByteStream
    fun control(
        session: Iap2Session,
        identification: Iap2IdentificationConfig,
        endpoint: Iap2WirelessCarPlayEndpoint,
        timeoutMillis: Long,
        onReady: () -> Unit,
        keepAliveAfterDeadline: () -> Boolean,
        /** Each frame the control loop does not handle itself: route guidance, now playing, calls, power. */
        onIncoming: (Iap2Frame) -> Unit,
        /** Answers the iPhone's location requests; null offers none. */
        location: Iap2LocationProvider?,
    ): Iap2WirelessControlResult
}

/**
 * The iAP2 stream to the iPhone over RFCOMM: the paired device at [configuredAddress], or else the one paired phone.
 * Closing the stream closes the link.
 */
internal fun openIphoneLink(
    bluetooth: Bluetooth,
    configuredAddress: String?,
    log: (String) -> Unit,
): BlockingDuplexByteStream {
    val iphone = selectIphone(bluetooth.pairedDevices(), configuredAddress)
    log("RFCOMM connecting to ${iphone.name} ${iphone.address}")
    return bluetooth.connectRfcomm(iphone.address, IAP2_IPHONE_UUID).toDuplexStream(log)
}

/** One source per attempt. An invalid part of a user's pair must never select the demo. */
internal class DesktopMfi(private val directory: Path) {
    private val demo = directory.resolveSibling("runtime").resolve("lib").resolve(DemoMfiBundle.FILE_NAME)

    private fun userSelected(): Boolean =
        (!Files.notExists(directory, NOFOLLOW_LINKS) && !Files.isDirectory(directory)) ||
            listOf("identity.pk8", "certificate.p7b").any { !Files.notExists(directory.resolve(it), NOFOLLOW_LINKS) }

    private fun user(onSignature: (Int) -> Unit): LocalMfiAuthenticationClient = try {
        LocalMfiAuthenticationClient.load(directory.toFile(), onSignature)
    } catch (error: Exception) {
        throw IllegalArgumentException("The user MFi files are incomplete, unreadable, or invalid. " +
            "Put a matching identity.pk8 and certificate.p7b in $directory", error)
    }

    fun load(onSignature: (Int) -> Unit = {}): LocalMfiAuthenticationClient {
        if (userSelected()) return user(onSignature)
        require(!Files.notExists(demo)) { "MFi files not found. Put identity.pk8 and certificate.p7b in $directory" }
        return try {
            val pair = DemoMfiBundle.read(demo)
            LocalMfiAuthenticationClient.load(pair.identity(), pair.certificate(), onSignature)
        } catch (error: Exception) {
            throw IllegalArgumentException("The demo MFi files could not be read. Reinstall ChairPlay or put a matching " +
                "identity.pk8 and certificate.p7b in $directory", error)
        }
    }

    fun checkUserAtStartup() {
        if (userSelected()) user {}
    }
}

/** The parts of this PC: its MFi files, Wi-Fi, Bluetooth radio, Bonjour, and the iPhone paired with it. */
internal class DesktopParts(
    private val config: DesktopConfig,
    private val log: (String) -> Unit,
    private val bluetooth: Bluetooth = Platforms.current.bluetooth,
) : WirelessParts {
    override val mfi = DesktopMfi(config.mfiDirectory().toPath()).load()

    /** Read for each bring-up, so a network changed on the start screen applies with the next connection. */
    override fun network(now: DesktopConfig) = DesktopNetwork(
        now.wifi ?: throw IOException("no Wi-Fi network is set: enter it on the start screen (wifi.ssid)"),
        now.ethernetAdapter,
    )

    override fun radioAddress() = bluetooth.radioAddress()

    override fun media(sink: MediaSink, microphoneEnabled: Boolean) = CarPlayMediaEngine(sink, microphoneEnabled)

    /** DesktopBonjour leaves earlier instances registered when a later address fails. */
    override fun advertise(config: AirPlayConfig, identity: AirPlayIdentity, addresses: List<InetAddress>) =
        DesktopBonjour(config, identity, addresses, log).also {
            try {
                it.start()
            } catch (error: Exception) {
                it.close()
                throw error
            }
        }

    override fun connectIphone() = openIphoneLink(bluetooth, config.iphoneAddress, log)

    override fun control(
        session: Iap2Session,
        identification: Iap2IdentificationConfig,
        endpoint: Iap2WirelessCarPlayEndpoint,
        timeoutMillis: Long,
        onReady: () -> Unit,
        keepAliveAfterDeadline: () -> Boolean,
        onIncoming: (Iap2Frame) -> Unit,
        location: Iap2LocationProvider?,
    ) = Iap2WirelessControlClient(session, Iap2MfiAuthenticationClient(mfi)).run(
        identification, endpoint, timeoutMillis, locationProvider = location,
        // Upstream's subscriptions have just gone out on this link; ours ask for more of the same.
        onReady = {
            onReady()
            DataSubscriptions.send({ session.send(it, SUBSCRIPTION_SEND_TIMEOUT_MILLIS) }, log)
        },
        onIncoming = onIncoming, keepAliveAfterDeadline = keepAliveAfterDeadline, onProgress = log,
    )
}
