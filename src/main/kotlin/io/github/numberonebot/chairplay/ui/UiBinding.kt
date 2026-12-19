package io.github.numberonebot.chairplay.ui

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException

/** Where the UI's server listens: 127.0.0.1, or with ui.network on, every address (0.0.0.0). */
internal fun uiBindAddress(network: Boolean): InetAddress =
    if (network) InetAddress.getByName("0.0.0.0") else InetAddress.getLoopbackAddress()

/**
 * The UI's HTTP server on [address] and [port] (ui.port), not started yet.
 *
 * When the port is taken it uses a free one for this run, and [log] says which. Windows can also keep a port
 * for itself: an excluded port range refuses the bind with no one listening. A failure on a free port is thrown.
 */
internal fun openHttpServer(port: Int, address: InetAddress, log: (String) -> Unit): HttpServer =
    try {
        HttpServer.create(InetSocketAddress(address, port), 0)
    } catch (error: SocketException) {
        // BindException is one; Windows' excluded ports give a plain SocketException.
        HttpServer.create(InetSocketAddress(address, 0), 0).also {
            log("UI port $port is in use; this run uses ${it.address.port}")
        }
    }
