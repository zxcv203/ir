package com.example.transport

import android.annotation.SuppressLint
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Base64
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteDeviceEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * Wi-Fi (LAN) Smart TV transport engine implementing:
 * - Parallel **SSDP** (`M-SEARCH` multicast UDP) + **mDNS (`NsdManager`)** local discovery.
 * - **Samsung Smart TV** (WSS port `8002`, JSON `ms.remote.control`, token persistence).
 * - **LG webOS** (WebSocket SSAP port `3000`, `register` handshake, `client-key` persistence).
 * - **Roku** (HTTP POST ECP port `8060`, `/keypress/<Key>`).
 */
class WifiRemoteManager(
    context: Context,
    private val onPairingTokenUpdated: (deviceId: Long, token: String) -> Unit
) : RemoteTransport {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val connectionType: ConnectionType = ConnectionType.WIFI

    private val _connectionStates = MutableStateFlow<Map<Long, TransportConnectionState>>(emptyMap())
    override val connectionStates: StateFlow<Map<Long, TransportConnectionState>> = _connectionStates.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredWifiDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredWifiDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val activeSockets = ConcurrentHashMap<Long, WebSocket>()
    private val lgRequestCounter = AtomicInteger(1)
    private var scanJob: Job? = null
    private val nsdListeners = mutableListOf<NsdManager.DiscoveryListener>()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    /**
     * Dedicated LAN-only OkHttpClient used exclusively for Samsung Smart TV WSS on port 8002,
     * which serves a self-signed certificate on private local Wi-Fi networks.
     */
    private val samsungLanWsClient: OkHttpClient by lazy {
        @SuppressLint("CustomX509TrustManager")
        val trustLocalTvCert = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustLocalTvCert), SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustLocalTvCert)
            .hostnameVerifier { hostname, _ -> isPrivateLanHost(hostname) }
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    private val lgWsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    // --- Local Network Discovery (SSDP + mDNS) ---

    fun startDiscovery() {
        stopDiscovery()
        _discoveredDevices.value = emptyList()
        _isScanning.value = true

        scanJob = scope.launch {
            val foundByIp = ConcurrentHashMap<String, DiscoveredWifiDevice>()
            fun publish(device: DiscoveredWifiDevice) {
                foundByIp.putIfAbsent(device.ip, device)
                _discoveredDevices.value = foundByIp.values.sortedBy { it.brand.ordinal }
            }

            val mdnsJob = launch { runMdnsDiscovery(::publish) }
            val ssdpJob = launch { runSsdpDiscovery(::publish) }

            delay(SCAN_TIMEOUT_MS)
            mdnsJob.cancel()
            ssdpJob.cancel()
            stopNsdListeners()
            _isScanning.value = false
        }
    }

    fun stopDiscovery() {
        scanJob?.cancel()
        scanJob = null
        stopNsdListeners()
        _isScanning.value = false
    }

    private fun runSsdpDiscovery(onFound: (DiscoveredWifiDevice) -> Unit) {
        val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("PulseIR-SSDP")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply { soTimeout = 1_500 }
            val group = InetAddress.getByName(SSDP_MULTICAST_ADDR)
            val targets = listOf(
                "roku:ecp",
                "urn:lge-com:service:webos-second-screen:1",
                "urn:samsung.com:device:RemoteControlReceiver:1",
                "ssdp:all"
            )
            for (st in targets) {
                val query = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: $SSDP_MULTICAST_ADDR:$SSDP_PORT\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $st\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                runCatching {
                    socket.send(DatagramPacket(query, query.size, group, SSDP_PORT))
                }
            }

            val buffer = ByteArray(2048)
            val deadline = System.currentTimeMillis() + SCAN_TIMEOUT_MS - 300L
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                    val responseText = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val senderIp = packet.address?.hostAddress ?: continue
                    parseSsdpResponse(responseText, senderIp)?.let(onFound)
                } catch (_: SocketTimeoutException) {
                    // Continue until deadline
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Network unavailable or multicast blocked by router
        } finally {
            runCatching { socket?.close() }
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }

    private fun runMdnsDiscovery(onFound: (DiscoveredWifiDevice) -> Unit) {
        val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        val serviceTypes = listOf(
            "_lg-smart-tv._tcp." to WifiTvBrand.LG_WEBOS,
            "_samsungtv._tcp." to WifiTvBrand.SAMSUNG,
            "_roku._tcp." to WifiTvBrand.ROKU
        )
        for ((serviceType, brand) in serviceTypes) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onServiceLost(service: NsdServiceInfo) = Unit
                override fun onServiceFound(service: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    runCatching {
                        nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val hostIp = info.host?.hostAddress ?: return
                                if (!isValidIpv4(hostIp)) return
                                val name = info.serviceName.ifBlank { "${brand.displayName} TV" }
                                onFound(
                                    DiscoveredWifiDevice(
                                        ip = hostIp,
                                        port = brand.defaultPort,
                                        name = name,
                                        brand = brand,
                                        source = "mDNS"
                                    )
                                )
                            }
                        })
                    }
                }
            }
            synchronized(nsdListeners) { nsdListeners.add(listener) }
            runCatching {
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }
    }

    private fun stopNsdListeners() {
        val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        synchronized(nsdListeners) {
            for (listener in nsdListeners) {
                runCatching { nsdManager.stopServiceDiscovery(listener) }
            }
            nsdListeners.clear()
        }
    }

    // --- Connection Lifecycle ---

    override suspend fun connect(device: RemoteDeviceEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val host = device.hostAddress?.trim().orEmpty()
        if (host.isEmpty() || !isValidIpv4(host)) {
            setState(device.id, TransportConnectionState.Disconnected("Invalid IP address"))
            return@withContext Result.failure(IllegalArgumentException("Invalid IP address: $host"))
        }
        val brand = device.tvBrand ?: WifiTvBrand.SAMSUNG
        val port = device.port ?: brand.defaultPort

        setState(device.id, TransportConnectionState.Connecting("Connecting to $host…"))

        when (brand) {
            WifiTvBrand.ROKU -> {
                val req = Request.Builder()
                    .url("http://$host:$port/query/device-info")
                    .get()
                    .build()
                runCatching {
                    httpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) error("HTTP ${res.code}")
                    }
                    setState(device.id, TransportConnectionState.Connected("Roku • $host"))
                }.onFailure { err ->
                    setState(device.id, TransportConnectionState.Disconnected(err.message ?: "Unreachable"))
                }
            }

            WifiTvBrand.SAMSUNG -> {
                activeSockets.remove(device.id)?.close(1000, "Reconnect")
                val appNameB64 = Base64.encodeToString("PulseIR".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val tokenQuery = device.pairingToken?.takeIf { it.isNotBlank() }?.let { "&token=$it" }.orEmpty()
                val wsUrl = "wss://$host:$port/api/v2/channels/samsung.remote.control?name=$appNameB64$tokenQuery"
                val request = Request.Builder().url(wsUrl).build()
                val ws = samsungLanWsClient.newWebSocket(request, SamsungSocketListener(device.id, host))
                activeSockets[device.id] = ws
                Result.success(Unit)
            }

            WifiTvBrand.LG_WEBOS -> {
                activeSockets.remove(device.id)?.close(1000, "Reconnect")
                val wsUrl = "ws://$host:$port"
                val request = Request.Builder().url(wsUrl).build()
                val ws = lgWsClient.newWebSocket(
                    request,
                    LgWebOsSocketListener(device.id, host, device.pairingToken)
                )
                activeSockets[device.id] = ws
                Result.success(Unit)
            }
        }
    }

    override suspend fun disconnect(device: RemoteDeviceEntity) {
        activeSockets.remove(device.id)?.close(1000, "User disconnected")
        setState(device.id, TransportConnectionState.Disconnected("Disconnected"))
    }

    // --- Command Dispatch ---

    override suspend fun sendButton(
        device: RemoteDeviceEntity,
        button: RemoteButtonEntity
    ): TransportSendResult = withContext(Dispatchers.IO) {
        val host = device.hostAddress?.trim().orEmpty()
        val brand = device.tvBrand ?: WifiTvBrand.SAMSUNG
        val port = device.port ?: brand.defaultPort
        val commandKey = RemoteCommandKeys.resolve(button)

        if (host.isEmpty()) {
            return@withContext TransportSendResult.Error(button.label, ConnectionType.WIFI, "Missing TV IP address")
        }

        when (brand) {
            WifiTvBrand.ROKU -> sendRokuKey(host, port, button.label, mapRokuKey(commandKey))

            WifiTvBrand.SAMSUNG -> {
                val keyCode = mapSamsungKey(commandKey)
                val ws = activeSockets[device.id]
                if (ws == null) {
                    connect(device)
                    return@withContext TransportSendResult.Error(
                        button.label,
                        ConnectionType.WIFI,
                        "Connecting to Samsung TV at $host… tap again in a second."
                    )
                }
                val payload = JSONObject().apply {
                    put("method", "ms.remote.control")
                    put("params", JSONObject().apply {
                        put("Cmd", "Click")
                        put("DataOfCmd", keyCode)
                        put("Option", "false")
                        put("TypeOfRemote", "SendRemoteKey")
                    })
                }.toString()
                val sent = ws.send(payload)
                if (sent) {
                    TransportSendResult.Sent(button.label, ConnectionType.WIFI, "Samsung WSS • $keyCode")
                } else {
                    TransportSendResult.Error(button.label, ConnectionType.WIFI, "Samsung socket not ready")
                }
            }

            WifiTvBrand.LG_WEBOS -> {
                val ws = activeSockets[device.id]
                if (ws == null) {
                    connect(device)
                    return@withContext TransportSendResult.Error(
                        button.label,
                        ConnectionType.WIFI,
                        "Connecting to LG webOS at $host… tap again once paired."
                    )
                }
                val uri = mapLgSsapUri(commandKey)
                    ?: return@withContext TransportSendResult.Error(
                        button.label,
                        ConnectionType.WIFI,
                        "Key '$commandKey' requires LG pointer socket or isn't mapped."
                    )
                val reqId = "pulse_${lgRequestCounter.getAndIncrement()}"
                val payload = JSONObject().apply {
                    put("id", reqId)
                    put("type", "request")
                    put("uri", uri)
                }.toString()
                val sent = ws.send(payload)
                if (sent) {
                    TransportSendResult.Sent(button.label, ConnectionType.WIFI, "LG SSAP • $commandKey")
                } else {
                    TransportSendResult.Error(button.label, ConnectionType.WIFI, "LG webOS socket not ready")
                }
            }
        }
    }

    override suspend fun sendText(device: RemoteDeviceEntity, text: String): TransportSendResult =
        withContext(Dispatchers.IO) {
            val cleaned = text.trim()
            if (cleaned.isEmpty()) {
                return@withContext TransportSendResult.Error("Text", ConnectionType.WIFI, "Nothing to send")
            }
            val host = device.hostAddress?.trim().orEmpty()
            val brand = device.tvBrand ?: WifiTvBrand.SAMSUNG
            val port = device.port ?: brand.defaultPort

            when (brand) {
                WifiTvBrand.ROKU -> {
                    var ok = true
                    for (ch in cleaned) {
                        val encoded = URLEncoder.encode(ch.toString(), "UTF-8").replace("+", "%20")
                        val res = sendRokuKey(host, port, "Text", "Lit_$encoded")
                        if (res is TransportSendResult.Error) {
                            ok = false
                            break
                        }
                    }
                    if (ok) {
                        TransportSendResult.Sent("Text", ConnectionType.WIFI, "Roku ECP • ${cleaned.length} chars")
                    } else {
                        TransportSendResult.Error("Text", ConnectionType.WIFI, "Failed sending text to Roku")
                    }
                }

                WifiTvBrand.SAMSUNG -> {
                    val ws = activeSockets[device.id]
                        ?: return@withContext TransportSendResult.Error("Text", ConnectionType.WIFI, "Not connected")
                    val b64 = Base64.encodeToString(cleaned.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    val payload = JSONObject().apply {
                        put("method", "ms.remote.control")
                        put("params", JSONObject().apply {
                            put("Cmd", b64)
                            put("DataOfCmd", "base64")
                            put("TypeOfRemote", "SendInputString")
                        })
                    }.toString()
                    if (ws.send(payload)) {
                        TransportSendResult.Sent("Text", ConnectionType.WIFI, "Samsung WSS • ${cleaned.length} chars")
                    } else {
                        TransportSendResult.Error("Text", ConnectionType.WIFI, "Failed sending text")
                    }
                }

                WifiTvBrand.LG_WEBOS -> {
                    val ws = activeSockets[device.id]
                        ?: return@withContext TransportSendResult.Error("Text", ConnectionType.WIFI, "Not connected")
                    val payload = JSONObject().apply {
                        put("id", "pulse_${lgRequestCounter.getAndIncrement()}")
                        put("type", "request")
                        put("uri", "ssap://com.webos.service.ime/insertText")
                        put("payload", JSONObject().apply {
                            put("text", cleaned)
                            put("replace", 0)
                        })
                    }.toString()
                    if (ws.send(payload)) {
                        TransportSendResult.Sent("Text", ConnectionType.WIFI, "LG IME • ${cleaned.length} chars")
                    } else {
                        TransportSendResult.Error("Text", ConnectionType.WIFI, "Failed sending text")
                    }
                }
            }
        }

    private fun sendRokuKey(host: String, port: Int, label: String, rokuKey: String): TransportSendResult {
        val req = Request.Builder()
            .url("http://$host:$port/keypress/$rokuKey")
            .post("".toRequestBody("text/plain".toMediaType()))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
            }
            TransportSendResult.Sent(label, ConnectionType.WIFI, "Roku ECP • $rokuKey")
        }.getOrElse { err ->
            TransportSendResult.Error(label, ConnectionType.WIFI, err.message ?: "Roku request failed")
        }
    }

    /**
     * Quick TCP reachability check used for Smart Auto-Reconnect & LAN status ping.
     */
    suspend fun pingHost(host: String, port: Int, timeoutMs: Int = 1_500): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                java.net.Socket().use { socket ->
                    socket.connect(java.net.InetSocketAddress(host.trim(), port), timeoutMs)
                    true
                }
            }.getOrDefault(false)
        }

    /**
     * Launches popular streaming apps or HDMI inputs directly on Samsung, LG webOS, or Roku TVs.
     */
    suspend fun launchApp(device: RemoteDeviceEntity, appKey: String): TransportSendResult =
        withContext(Dispatchers.IO) {
            val host = device.hostAddress?.trim().orEmpty()
            val brand = device.tvBrand ?: WifiTvBrand.SAMSUNG
            val port = device.port ?: brand.defaultPort
            if (host.isEmpty()) {
                return@withContext TransportSendResult.Error(appKey, ConnectionType.WIFI, "Missing TV IP")
            }

            when (brand) {
                WifiTvBrand.ROKU -> {
                    val appId = rokuAppId(appKey)
                        ?: return@withContext sendRokuKey(host, port, appKey, rokuInputKey(appKey))
                    val req = Request.Builder()
                        .url("http://$host:$port/launch/$appId")
                        .post("".toRequestBody("text/plain".toMediaType()))
                        .build()
                    runCatching {
                        httpClient.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) error("HTTP ${res.code}")
                        }
                        TransportSendResult.Sent(appKey, ConnectionType.WIFI, "Roku Launch • $appKey")
                    }.getOrElse { err ->
                        TransportSendResult.Error(appKey, ConnectionType.WIFI, err.message ?: "Launch failed")
                    }
                }

                WifiTvBrand.SAMSUNG -> {
                    val ws = activeSockets[device.id]
                        ?: return@withContext TransportSendResult.Error(appKey, ConnectionType.WIFI, "Connect to Samsung TV first")
                    val appId = samsungAppId(appKey)
                    if (appId == null) {
                        val key = if (appKey == RemoteCommandKeys.APP_HDMI_1) "KEY_HDMI1" else "KEY_HDMI2"
                        val keyPayload = JSONObject().apply {
                            put("method", "ms.remote.control")
                            put("params", JSONObject().apply {
                                put("Cmd", "Click")
                                put("DataOfCmd", key)
                                put("Option", "false")
                                put("TypeOfRemote", "SendRemoteKey")
                            })
                        }.toString()
                        return@withContext if (ws.send(keyPayload)) {
                            TransportSendResult.Sent(appKey, ConnectionType.WIFI, "Samsung • $key")
                        } else {
                            TransportSendResult.Error(appKey, ConnectionType.WIFI, "Socket not ready")
                        }
                    }
                    val payload = JSONObject().apply {
                        put("method", "ms.channel.emit")
                        put("params", JSONObject().apply {
                            put("event", "ed.apps.launch")
                            put("to", "host")
                            put("data", JSONObject().apply {
                                put("appId", appId)
                                put("action_type", "DEEP_LINK")
                            })
                        })
                    }.toString()
                    if (ws.send(payload)) {
                        TransportSendResult.Sent(appKey, ConnectionType.WIFI, "Samsung Launch • $appKey")
                    } else {
                        TransportSendResult.Error(appKey, ConnectionType.WIFI, "Socket not ready")
                    }
                }

                WifiTvBrand.LG_WEBOS -> {
                    val ws = activeSockets[device.id]
                        ?: return@withContext TransportSendResult.Error(appKey, ConnectionType.WIFI, "Connect to LG TV first")
                    val appId = lgAppId(appKey)
                        ?: return@withContext TransportSendResult.Error(appKey, ConnectionType.WIFI, "App not mapped for LG")
                    val payload = JSONObject().apply {
                        put("id", "pulse_${lgRequestCounter.getAndIncrement()}")
                        put("type", "request")
                        put("uri", "ssap://system.launcher/launch")
                        put("payload", JSONObject().put("id", appId))
                    }.toString()
                    if (ws.send(payload)) {
                        TransportSendResult.Sent(appKey, ConnectionType.WIFI, "LG Launch • $appKey")
                    } else {
                        TransportSendResult.Error(appKey, ConnectionType.WIFI, "Socket not ready")
                    }
                }
            }
        }

    private fun setState(deviceId: Long, state: TransportConnectionState) {
        _connectionStates.update { it + (deviceId to state) }
    }

    // --- WebSocket Listeners ---

    private inner class SamsungSocketListener(
        private val deviceId: Long,
        private val host: String
    ) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            setState(deviceId, TransportConnectionState.PairingRequired("Approve PulseIR on your Samsung TV"))
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching {
                val json = JSONObject(text)
                val event = json.optString("event")
                if (event == "ms.channel.connect") {
                    val token = json.optJSONObject("data")?.optString("token").orEmpty()
                    if (token.isNotBlank()) onPairingTokenUpdated(deviceId, token)
                    setState(deviceId, TransportConnectionState.Connected("Samsung • $host"))
                } else if (event == "ms.channel.unauthorized") {
                    setState(deviceId, TransportConnectionState.PairingRequired("Pairing denied on TV — retry"))
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            activeSockets.remove(deviceId)
            setState(deviceId, TransportConnectionState.Disconnected(t.message ?: "Connection lost"))
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            activeSockets.remove(deviceId)
            setState(deviceId, TransportConnectionState.Disconnected(reason.ifBlank { "Closed" }))
        }
    }

    private inner class LgWebOsSocketListener(
        private val deviceId: Long,
        private val host: String,
        private val savedClientKey: String?
    ) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            val regPayload = JSONObject().apply {
                put("type", "register")
                put("id", "register_0")
                put("payload", JSONObject().apply {
                    put("forcePairing", false)
                    put("pairingType", "PROMPT")
                    if (!savedClientKey.isNullOrBlank()) {
                        put("client-key", savedClientKey)
                    }
                    put("manifest", JSONObject().apply {
                        put("manifestVersion", 1)
                        put("appVersion", "1.0")
                        put("permissions", JSONArray(listOf("READ_POWER_STATE", "CONTROL_POWER", "CONTROL_AUDIO", "CONTROL_DISPLAY", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_TV", "CONTROL_INPUT_TEXT", "LAUNCH", "WRITE_NOTIFICATION_TOAST")))
                    })
                })
            }.toString()
            webSocket.send(regPayload)
            setState(deviceId, TransportConnectionState.PairingRequired("Accept pairing prompt on LG TV"))
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching {
                val json = JSONObject(text)
                if (json.optString("type") == "registered") {
                    val clientKey = json.optJSONObject("payload")?.optString("client-key").orEmpty()
                    if (clientKey.isNotBlank()) onPairingTokenUpdated(deviceId, clientKey)
                    setState(deviceId, TransportConnectionState.Connected("LG webOS • $host"))
                } else if (json.optString("type") == "error") {
                    setState(deviceId, TransportConnectionState.Disconnected(json.optString("error", "LG error")))
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            activeSockets.remove(deviceId)
            setState(deviceId, TransportConnectionState.Disconnected(t.message ?: "Connection lost"))
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            activeSockets.remove(deviceId)
            setState(deviceId, TransportConnectionState.Disconnected(reason.ifBlank { "Closed" }))
        }
    }

    fun release() {
        stopDiscovery()
        activeSockets.values.forEach { it.close(1000, "App closed") }
        activeSockets.clear()
    }

    companion object {
        private const val SSDP_MULTICAST_ADDR = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val SCAN_TIMEOUT_MS = 4_500L

        internal fun isValidIpv4(ip: String): Boolean {
            val parts = ip.trim().split(".")
            if (parts.size != 4) return false
            return parts.all { part ->
                part.isNotEmpty() && part.all(Char::isDigit) && (part.toIntOrNull() in 0..255)
            }
        }

        private fun isPrivateLanHost(host: String): Boolean {
            return host.startsWith("192.168.") ||
                host.startsWith("10.") ||
                host.startsWith("172.") ||
                host == "localhost" ||
                host == "127.0.0.1"
        }

        internal fun parseSsdpResponse(raw: String, senderIp: String): DiscoveredWifiDevice? {
            if (!isValidIpv4(senderIp)) return null
            val lower = raw.lowercase()
            return when {
                lower.contains("roku:ecp") || lower.contains("roku") ->
                    DiscoveredWifiDevice(senderIp, WifiTvBrand.ROKU.defaultPort, "Roku ($senderIp)", WifiTvBrand.ROKU, "SSDP")
                lower.contains("webos") || lower.contains("lge-com") ->
                    DiscoveredWifiDevice(senderIp, WifiTvBrand.LG_WEBOS.defaultPort, "LG webOS ($senderIp)", WifiTvBrand.LG_WEBOS, "SSDP")
                lower.contains("samsung") ->
                    DiscoveredWifiDevice(senderIp, WifiTvBrand.SAMSUNG.defaultPort, "Samsung TV ($senderIp)", WifiTvBrand.SAMSUNG, "SSDP")
                else -> null
            }
        }

        internal fun mapSamsungKey(commandKey: String): String = when (commandKey.uppercase()) {
            RemoteCommandKeys.POWER -> "KEY_POWER"
            RemoteCommandKeys.MUTE -> "KEY_MUTE"
            RemoteCommandKeys.VOL_UP -> "KEY_VOLUP"
            RemoteCommandKeys.VOL_DOWN -> "KEY_VOLDOWN"
            RemoteCommandKeys.CH_UP -> "KEY_CHUP"
            RemoteCommandKeys.CH_DOWN -> "KEY_CHDOWN"
            RemoteCommandKeys.DPAD_UP -> "KEY_UP"
            RemoteCommandKeys.DPAD_DOWN -> "KEY_DOWN"
            RemoteCommandKeys.DPAD_LEFT -> "KEY_LEFT"
            RemoteCommandKeys.DPAD_RIGHT -> "KEY_RIGHT"
            RemoteCommandKeys.DPAD_OK, RemoteCommandKeys.ENTER -> "KEY_ENTER"
            RemoteCommandKeys.HOME -> "KEY_HOME"
            RemoteCommandKeys.BACK -> "KEY_RETURN"
            RemoteCommandKeys.MENU -> "KEY_MENU"
            RemoteCommandKeys.SOURCE -> "KEY_SOURCE"
            RemoteCommandKeys.PLAY_PAUSE -> "KEY_PLAY"
            RemoteCommandKeys.STOP -> "KEY_STOP"
            RemoteCommandKeys.NEXT -> "KEY_FF"
            RemoteCommandKeys.PREV -> "KEY_REWIND"
            RemoteCommandKeys.REWIND -> "KEY_REWIND"
            RemoteCommandKeys.FAST_FWD -> "KEY_FF"
            RemoteCommandKeys.DIGIT_0 -> "KEY_0"
            RemoteCommandKeys.DIGIT_1 -> "KEY_1"
            RemoteCommandKeys.DIGIT_2 -> "KEY_2"
            RemoteCommandKeys.DIGIT_3 -> "KEY_3"
            RemoteCommandKeys.DIGIT_4 -> "KEY_4"
            RemoteCommandKeys.DIGIT_5 -> "KEY_5"
            RemoteCommandKeys.DIGIT_6 -> "KEY_6"
            RemoteCommandKeys.DIGIT_7 -> "KEY_7"
            RemoteCommandKeys.DIGIT_8 -> "KEY_8"
            RemoteCommandKeys.DIGIT_9 -> "KEY_9"
            else -> "KEY_ENTER"
        }

        internal fun mapLgSsapUri(commandKey: String): String? = when (commandKey.uppercase()) {
            RemoteCommandKeys.POWER -> "ssap://system/turnOff"
            RemoteCommandKeys.MUTE -> "ssap://audio/setMute"
            RemoteCommandKeys.VOL_UP -> "ssap://audio/volumeUp"
            RemoteCommandKeys.VOL_DOWN -> "ssap://audio/volumeDown"
            RemoteCommandKeys.CH_UP -> "ssap://tv/channelUp"
            RemoteCommandKeys.CH_DOWN -> "ssap://tv/channelDown"
            RemoteCommandKeys.HOME -> "ssap://system.launcher/open"
            RemoteCommandKeys.PLAY_PAUSE -> "ssap://media.controls/play"
            RemoteCommandKeys.STOP -> "ssap://media.controls/stop"
            RemoteCommandKeys.FAST_FWD, RemoteCommandKeys.NEXT -> "ssap://media.controls/fastForward"
            RemoteCommandKeys.REWIND, RemoteCommandKeys.PREV -> "ssap://media.controls/rewind"
            RemoteCommandKeys.ENTER -> "ssap://com.webos.service.ime/sendEnterKey"
            else -> null
        }

        internal fun mapRokuKey(commandKey: String): String = when (commandKey.uppercase()) {
            RemoteCommandKeys.POWER -> "Power"
            RemoteCommandKeys.MUTE -> "VolumeMute"
            RemoteCommandKeys.VOL_UP -> "VolumeUp"
            RemoteCommandKeys.VOL_DOWN -> "VolumeDown"
            RemoteCommandKeys.CH_UP -> "ChannelUp"
            RemoteCommandKeys.CH_DOWN -> "ChannelDown"
            RemoteCommandKeys.DPAD_UP -> "Up"
            RemoteCommandKeys.DPAD_DOWN -> "Down"
            RemoteCommandKeys.DPAD_LEFT -> "Left"
            RemoteCommandKeys.DPAD_RIGHT -> "Right"
            RemoteCommandKeys.DPAD_OK, RemoteCommandKeys.ENTER -> "Select"
            RemoteCommandKeys.HOME -> "Home"
            RemoteCommandKeys.BACK -> "Back"
            RemoteCommandKeys.MENU -> "Info"
            RemoteCommandKeys.SOURCE -> "InputTuner"
            RemoteCommandKeys.PLAY_PAUSE -> "Play"
            RemoteCommandKeys.STOP -> "Play"
            RemoteCommandKeys.NEXT, RemoteCommandKeys.FAST_FWD -> "Fwd"
            RemoteCommandKeys.PREV, RemoteCommandKeys.REWIND -> "Rev"
            RemoteCommandKeys.BACKSPACE -> "Backspace"
            RemoteCommandKeys.DIGIT_0 -> "Lit_0"
            RemoteCommandKeys.DIGIT_1 -> "Lit_1"
            RemoteCommandKeys.DIGIT_2 -> "Lit_2"
            RemoteCommandKeys.DIGIT_3 -> "Lit_3"
            RemoteCommandKeys.DIGIT_4 -> "Lit_4"
            RemoteCommandKeys.DIGIT_5 -> "Lit_5"
            RemoteCommandKeys.DIGIT_6 -> "Lit_6"
            RemoteCommandKeys.DIGIT_7 -> "Lit_7"
            RemoteCommandKeys.DIGIT_8 -> "Lit_8"
            RemoteCommandKeys.DIGIT_9 -> "Lit_9"
            else -> "Select"
        }

        internal fun samsungAppId(appKey: String): String? = when (appKey) {
            RemoteCommandKeys.APP_NETFLIX -> "3201907018807"
            RemoteCommandKeys.APP_YOUTUBE -> "111299001912"
            RemoteCommandKeys.APP_PRIME -> "3201910019365"
            RemoteCommandKeys.APP_SPOTIFY -> "3201606009684"
            else -> null
        }

        internal fun lgAppId(appKey: String): String? = when (appKey) {
            RemoteCommandKeys.APP_NETFLIX -> "netflix"
            RemoteCommandKeys.APP_YOUTUBE -> "youtube.leanback.v4"
            RemoteCommandKeys.APP_PRIME -> "amazon"
            RemoteCommandKeys.APP_SPOTIFY -> "spotify-beehive"
            RemoteCommandKeys.APP_HDMI_1 -> "com.webos.app.hdmi1"
            RemoteCommandKeys.APP_HDMI_2 -> "com.webos.app.hdmi2"
            else -> null
        }

        internal fun rokuAppId(appKey: String): String? = when (appKey) {
            RemoteCommandKeys.APP_NETFLIX -> "12"
            RemoteCommandKeys.APP_YOUTUBE -> "837"
            RemoteCommandKeys.APP_PRIME -> "13"
            RemoteCommandKeys.APP_SPOTIFY -> "22297"
            else -> null
        }

        private fun rokuInputKey(appKey: String): String = when (appKey) {
            RemoteCommandKeys.APP_HDMI_1 -> "InputHDMI1"
            RemoteCommandKeys.APP_HDMI_2 -> "InputHDMI2"
            else -> "Home"
        }
    }
}
