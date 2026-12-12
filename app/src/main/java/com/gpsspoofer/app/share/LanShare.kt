package com.gpsspoofer.app.share

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Another phone on the same network that has GPS Spoofer open. */
data class Peer(val name: String, val info: NsdServiceInfo)

/**
 * Shares routes between phones on the same Wi-Fi, without any server.
 *
 * Each phone with the app open listens on a random TCP port and advertises it over mDNS
 * (Android's NsdManager). The sender browses for that service, resolves the one the user
 * picks, connects, and writes the route as one line of JSON. The receiver replies OK, then
 * shows an Accept / Decline prompt; nothing is replaced until the user accepts.
 */
class LanShare(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager

    val deviceName: String = (
        runCatching { Settings.Global.getString(app.contentResolver, "device_name") }.getOrNull()
            ?: Build.MODEL
        ).ifBlank { "Android phone" }.take(40)

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val _incoming = MutableStateFlow<SharedRoute?>(null)
    /** A route another phone sent, waiting for the user to accept or decline. */
    val incoming: StateFlow<SharedRoute?> = _incoming.asStateFlow()

    // Receiving

    private var server: ServerSocket? = null
    private var serverJob: Job? = null
    private var registration: NsdManager.RegistrationListener? = null
    /** NSD may rename us on a clash, so remember the name it actually registered. */
    @Volatile private var registeredName: String? = null

    fun startReceiving() {
        if (serverJob != null) return
        val socket = runCatching { ServerSocket(0) }.getOrElse {
            Log.w(TAG, "Could not open share socket", it)
            return
        }
        server = socket
        serverJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { handle(client) }
            }
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                registeredName = info.serviceName
                _peers.update { list -> list.filterNot { it.name == info.serviceName } }
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "NSD registration failed: $errorCode")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        val info = NsdServiceInfo().apply {
            serviceName = deviceName
            serviceType = SERVICE_TYPE
            port = socket.localPort
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onSuccess { registration = listener }
            .onFailure { Log.w(TAG, "NSD register threw", it) }
    }

    fun stopReceiving() {
        registration?.let { runCatching { nsd.unregisterService(it) } }
        registration = null
        registeredName = null
        runCatching { server?.close() }
        server = null
        serverJob?.cancel()
        serverJob = null
    }

    private fun handle(client: Socket) = client.use { s ->
        s.soTimeout = 10_000
        val reply = runCatching {
            val text = readLine(s.getInputStream().buffered())
            val route = SharedRoute.fromJson(text)
            if (_incoming.value != null) "BUSY"
            else {
                _incoming.value = route
                "OK"
            }
        }.getOrElse { "ERR ${it.message ?: "bad request"}" }
        runCatching {
            s.getOutputStream().apply {
                write((reply.replace('\n', ' ') + "\n").toByteArray())
                flush()
            }
        }
    }

    fun dismissIncoming() {
        _incoming.value = null
    }

    // Finding phones

    private var discovery: NsdManager.DiscoveryListener? = null

    fun startDiscovery() {
        if (discovery != null) return
        _peers.value = emptyList()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceName == registeredName) return
                _peers.update { list ->
                    list.filterNot { it.name == info.serviceName } + Peer(info.serviceName, info)
                }
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                _peers.update { list -> list.filterNot { it.name == info.serviceName } }
            }
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "NSD discovery failed: $errorCode")
                discovery = null
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onSuccess { discovery = listener }
            .onFailure { Log.w(TAG, "NSD discover threw", it) }
    }

    fun stopDiscovery() {
        discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discovery = null
    }

    // Sending

    /** Sends [route] to [peer]. Returns normally once the other phone has it on screen. */
    suspend fun send(peer: Peer, route: SharedRoute) {
        val resolved = withTimeout(10_000) { resolve(peer.info) }
        @Suppress("DEPRECATION")
        val host = resolved.host ?: error("Couldn't find ${peer.name} on the network")
        val reply = withContext(Dispatchers.IO) {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, resolved.port), 5_000)
                s.soTimeout = 10_000
                s.getOutputStream().apply {
                    write((route.toJson() + "\n").toByteArray())
                    flush()
                }
                readLine(s.getInputStream().buffered())
            }
        }
        when {
            reply == "OK" -> Unit
            reply == "BUSY" -> error("${peer.name} already has a route waiting to be accepted")
            reply.startsWith("ERR ") -> error(reply.removePrefix("ERR "))
            else -> error("Unexpected reply from ${peer.name}")
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo = suspendCancellableCoroutine { cont ->
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onServiceResolved(resolved: NsdServiceInfo) {
                if (cont.isActive) cont.resume(resolved)
            }
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                if (cont.isActive) cont.resumeWithException(
                    IllegalStateException("Couldn't reach ${info.serviceName} (error $errorCode)"),
                )
            }
        })
    }

    /** Reads up to the first newline, refusing anything bigger than [MAX_BYTES]. */
    private fun readLine(input: InputStream): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1 || b == '\n'.code) break
            out.write(b)
            if (out.size() > MAX_BYTES) throw IllegalArgumentException("Route is too large")
        }
        return out.toString(Charsets.UTF_8.name()).trim()
    }

    private companion object {
        const val TAG = "LanShare"
        const val SERVICE_TYPE = "_gpsspoofroute._tcp"
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}
