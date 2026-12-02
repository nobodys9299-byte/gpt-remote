package com.gptremote.mitv.wifi

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.gptremote.mitv.model.ConnectionStatus
import com.gptremote.mitv.model.MouseButton
import com.gptremote.mitv.model.RemoteButton
import com.gptremote.mitv.model.TransferHistoryItem
import com.gptremote.mitv.model.TransferProgress
import com.gptremote.mitv.model.TransferQueueItem
import kotlin.math.max
import com.gptremote.mitv.model.TransportMode
import com.gptremote.mitv.model.TvDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class SharedPcFile(
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long
)

data class TvBrowseEntry(
    val name: String,
    val remotePath: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val modifiedMs: Long = 0L,
    val isApk: Boolean = false,
    val packageName: String = ""
)

/**
 * Client for controlling a Windows / macOS / Linux PC over Wi-Fi, plus live PC screen mirroring
 * and two-way file sharing via GPT Remote PC companion.
 */
class WifiPcRemoteClient {

    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + networkExecutor.asCoroutineDispatcher())

    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _discoveredPcs = MutableStateFlow<List<TvDevice.WifiPc>>(emptyList())
    val discoveredPcs: StateFlow<List<TvDevice.WifiPc>> = _discoveredPcs.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _pcScreenBitmap = MutableStateFlow<Bitmap?>(null)
    val pcScreenBitmap: StateFlow<Bitmap?> = _pcScreenBitmap.asStateFlow()

    private val _isMirroringPc = MutableStateFlow(false)
    val isMirroringPc: StateFlow<Boolean> = _isMirroringPc.asStateFlow()

    private val _sharedFiles = MutableStateFlow<List<SharedPcFile>>(emptyList())
    val sharedFiles: StateFlow<List<SharedPcFile>> = _sharedFiles.asStateFlow()

    private val _isTransferringFile = MutableStateFlow(false)
    val isTransferringFile: StateFlow<Boolean> = _isTransferringFile.asStateFlow()

    private val _transferProgress = MutableStateFlow<TransferProgress?>(null)
    val transferProgress: StateFlow<TransferProgress?> = _transferProgress.asStateFlow()

    private val _pcTransferHistory = MutableStateFlow<List<TransferHistoryItem>>(emptyList())
    val pcTransferHistory: StateFlow<List<TransferHistoryItem>> = _pcTransferHistory.asStateFlow()

    private val _pcTransferQueue = MutableStateFlow<List<TransferQueueItem>>(emptyList())
    val pcTransferQueue: StateFlow<List<TransferQueueItem>> = _pcTransferQueue.asStateFlow()

    private val _discoveredTvCompanions = MutableStateFlow<List<TvDevice.WifiPc>>(emptyList())
    val discoveredTvCompanions: StateFlow<List<TvDevice.WifiPc>> = _discoveredTvCompanions.asStateFlow()

    private val _connectedTvCompanion = MutableStateFlow<TvDevice.WifiPc?>(null)
    val connectedTvCompanion: StateFlow<TvDevice.WifiPc?> = _connectedTvCompanion.asStateFlow()

    private val _tvSharedFiles = MutableStateFlow<List<SharedPcFile>>(emptyList())
    val tvSharedFiles: StateFlow<List<SharedPcFile>> = _tvSharedFiles.asStateFlow()

    private val _tvBrowsePath = MutableStateFlow("")
    val tvBrowsePath: StateFlow<String> = _tvBrowsePath.asStateFlow()

    private val _tvBrowseEntries = MutableStateFlow<List<TvBrowseEntry>>(emptyList())
    val tvBrowseEntries: StateFlow<List<TvBrowseEntry>> = _tvBrowseEntries.asStateFlow()

    private val _tvInstalledApps = MutableStateFlow<List<TvBrowseEntry>>(emptyList())
    val tvInstalledApps: StateFlow<List<TvBrowseEntry>> = _tvInstalledApps.asStateFlow()

    private val _isBrowsingTv = MutableStateFlow(false)
    val isBrowsingTv: StateFlow<Boolean> = _isBrowsingTv.asStateFlow()

    private val _tvTransferProgress = MutableStateFlow<TransferProgress?>(null)
    val tvTransferProgress: StateFlow<TransferProgress?> = _tvTransferProgress.asStateFlow()

    private val _tvTransferHistory = MutableStateFlow<List<TransferHistoryItem>>(emptyList())
    val tvTransferHistory: StateFlow<List<TransferHistoryItem>> = _tvTransferHistory.asStateFlow()

    private val _tvTransferQueue = MutableStateFlow<List<TransferQueueItem>>(emptyList())
    val tvTransferQueue: StateFlow<List<TransferQueueItem>> = _tvTransferQueue.asStateFlow()

    private fun appendPcHistory(item: TransferHistoryItem) {
        _pcTransferHistory.value = listOf(item) + _pcTransferHistory.value.take(99)
    }

    private fun appendTvHistory(item: TransferHistoryItem) {
        _tvTransferHistory.value = listOf(item) + _tvTransferHistory.value.take(99)
    }

    private var socket: Socket? = null
    private var writer: BufferedWriter? = null
    private var activeDevice: TvDevice.WifiPc? = null

    private val sendQueue = Channel<String>(Channel.UNLIMITED)
    private var senderJob: Job? = null
    private var mouseTickerJob: Job? = null
    private var scanJob: Job? = null
    private var connectJob: Job? = null
    private var readerJob: Job? = null
    private var pingJob: Job? = null
    private var mirrorJob: Job? = null
    private var mirrorSocket: Socket? = null
    private val userDisconnectedPc = AtomicBoolean(false)
    @Volatile private var lastConnectedPc: TvDevice.WifiPc? = null

    private data class PendingUploadSpec(
        val isTv: Boolean,
        val host: String,
        val authToken: String,
        val uris: List<Uri>,
        val startIndex: Int,
        val sessionId: String,
        val checkResume: Boolean = false
    )

    private data class PendingDownloadSpec(
        val isTv: Boolean,
        val host: String,
        val authToken: String,
        val fileName: String,
        val partFile: File,
        val totalBytes: Long,
        val queryOverride: String? = null
    )

    private val pcPausedFlag = AtomicBoolean(false)
    private val pcCancelledFlag = AtomicBoolean(false)
    private val tvPausedFlag = AtomicBoolean(false)
    private val tvCancelledFlag = AtomicBoolean(false)
    private var pcTransferJob: Job? = null
    private var tvTransferJob: Job? = null
    @Volatile private var pcHttpConn: HttpURLConnection? = null
    @Volatile private var tvHttpConn: HttpURLConnection? = null
    private var pcPausedUpload: PendingUploadSpec? = null
    private var pcPausedDownload: PendingDownloadSpec? = null
    private var tvPausedUpload: PendingUploadSpec? = null
    private var tvPausedDownload: PendingDownloadSpec? = null
    private var activePcSessionId: String? = null
    private var activeTvSessionId: String? = null

    private val pendingDx = AtomicInteger(0)
    private val pendingDy = AtomicInteger(0)
    private val pendingWheel = AtomicInteger(0)

    init {
        startWorkers()
    }

    val connectedHostIp: String?
        get() = activeDevice?.host ?: lastConnectedPc?.host

    private fun startWorkers() {
        senderJob = scope.launch {
            for (line in sendQueue) {
                val out = writer ?: continue
                runCatching {
                    out.write(line)
                    out.write("\n")
                    out.flush()
                }.onFailure {
                    // Close socket so readerJob's auto-reconnect recovers cleanly instead of wiping activeDevice
                    runCatching { socket?.close() }
                }
            }
        }

        mouseTickerJob = scope.launch {
            while (isActive) {
                val dx = pendingDx.getAndSet(0)
                val dy = pendingDy.getAndSet(0)
                val wheel = pendingWheel.getAndSet(0)
                if ((dx != 0 || dy != 0) && writer != null) {
                    val json = JSONObject()
                        .put("t", "move")
                        .put("dx", dx)
                        .put("dy", dy)
                        .toString()
                    sendQueue.trySend(json)
                }
                if (wheel != 0 && writer != null) {
                    val json = JSONObject()
                        .put("t", "scroll")
                        .put("dy", wheel)
                        .toString()
                    sendQueue.trySend(json)
                }
                delay(12)
            }
        }
    }

    fun startDiscovery() {
        scanJob?.cancel()
        scanJob = CoroutineScope(Dispatchers.IO).launch {
            _isScanning.value = true
            val found = ConcurrentHashMap<String, TvDevice.WifiPc>()
            val foundTvs = ConcurrentHashMap<String, TvDevice.WifiPc>()
            fun publishFound() {
                _discoveredPcs.value = found.values.sortedBy { it.name.lowercase() }
                _discoveredTvCompanions.value = foundTvs.values.sortedBy { it.name.lowercase() }
            }

            try {
                coroutineScope {
                    val interfaceInfo = collectLocalIpv4Info()

                    val udpJob = launch {
                        var udpSocket: DatagramSocket? = null
                        try {
                            udpSocket = DatagramSocket().apply {
                                broadcast = true
                                soTimeout = 500
                            }
                            val probe = DISCOVER_MAGIC.toByteArray(Charsets.UTF_8)
                            val targets = buildSet {
                                add(InetAddress.getByName("255.255.255.255"))
                                interfaceInfo.forEach { info -> info.broadcast?.let { add(it) } }
                            }
                            for (attempt in 0..1) {
                                for (target in targets) {
                                    runCatching {
                                        udpSocket.send(DatagramPacket(probe, probe.size, target, DISCOVERY_PORT))
                                    }
                                }
                                if (attempt == 0) delay(250)
                            }

                            val deadline = System.currentTimeMillis() + 2400L
                            val buf = ByteArray(1536)
                            while (isActive && System.currentTimeMillis() < deadline) {
                                try {
                                    val resp = DatagramPacket(buf, buf.size)
                                    udpSocket.receive(resp)
                                    val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                                    val json = JSONObject(text)
                                    val host = json.optString("host").takeIf { it.isNotBlank() }
                                        ?: resp.address.hostAddress ?: continue
                                    if (json.optString("kind") == "tv" || json.optString("service") == "gpt_remote_tv") {
                                        val port = json.optInt("tcp_port", DEFAULT_PORT)
                                        val name = json.optString("name", "Android TV ($host)")
                                        val token = json.optString("token")
                                        foundTvs["$host:$port"] = TvDevice.WifiPc("$host:$port", name, host, port, token)
                                        publishFound()
                                    } else if (json.optString("type") == "announce") {
                                        val port = json.optInt("port", DEFAULT_PORT)
                                        val name = json.optString("name", "Laptop ($host)")
                                        val os = json.optString("os", "Desktop")
                                        val id = "$host:$port"
                                        found[id] = TvDevice.WifiPc(id, name, host, port, os)
                                        publishFound()
                                    }
                                } catch (_: SocketTimeoutException) {
                                }
                            }
                        } catch (_: Exception) {
                        } finally {
                            runCatching { udpSocket?.close() }
                        }
                    }

                    val beaconJob = launch {
                        var beaconSock: DatagramSocket? = null
                        try {
                            beaconSock = DatagramSocket(TV_BEACON_PORT).apply {
                                reuseAddress = true
                                broadcast = true
                                soTimeout = 500
                            }
                            val deadline = System.currentTimeMillis() + 2400L
                            val buf = ByteArray(1536)
                            while (isActive && System.currentTimeMillis() < deadline) {
                                try {
                                    val resp = DatagramPacket(buf, buf.size)
                                    beaconSock.receive(resp)
                                    val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                                    val json = JSONObject(text)
                                    if (json.optString("kind") == "tv" || json.optString("service") == "gpt_remote_tv") {
                                        val host = json.optString("host").takeIf { it.isNotBlank() }
                                            ?: resp.address.hostAddress ?: continue
                                        val port = json.optInt("tcp_port", DEFAULT_PORT)
                                        val name = json.optString("name", "Android TV ($host)")
                                        val token = json.optString("token")
                                        foundTvs["$host:$port"] = TvDevice.WifiPc("$host:$port", name, host, port, token)
                                        publishFound()
                                    }
                                } catch (_: SocketTimeoutException) {
                                }
                            }
                        } catch (_: Exception) {
                        } finally {
                            runCatching { beaconSock?.close() }
                        }
                    }

                    val tcpSweepJob = launch {
                        val prefixes = interfaceInfo.mapNotNull { it.slash24Prefix }.distinct()
                        val semaphore = Semaphore(48)
                        val jobs = prefixes.flatMap { prefix ->
                            (1..254).map { hostOctet ->
                                val candidateIp = "$prefix.$hostOctet"
                                async {
                                    if (interfaceInfo.any { it.localIp == candidateIp }) return@async
                                    semaphore.withPermit {
                                        probeTcpPc(candidateIp, DEFAULT_PORT)?.let { pc ->
                                            found[pc.id] = pc
                                            publishFound()
                                        }
                                    }
                                }
                            }
                        }
                        jobs.awaitAll()
                    }

                    udpJob.join()
                    beaconJob.join()
                    tcpSweepJob.join()
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    private data class LocalNetInfo(
        val localIp: String,
        val broadcast: InetAddress?,
        val slash24Prefix: String?
    )

    private fun collectLocalIpv4Info(): List<LocalNetInfo> {
        val list = mutableListOf<LocalNetInfo>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    val inet = addr.address as? Inet4Address ?: continue
                    val host = inet.hostAddress ?: continue
                    if (host.startsWith("127.")) continue
                    val parts = host.split('.')
                    val prefix = if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}" else null
                    val fallbackBroadcast = prefix?.let {
                        runCatching { InetAddress.getByName("$it.255") }.getOrNull()
                    }
                    list += LocalNetInfo(host, addr.broadcast ?: fallbackBroadcast, prefix)
                }
            }
        }
        return list
    }

    private fun probeTcpPc(host: String, port: Int): TvDevice.WifiPc? {
        var s: Socket? = null
        return try {
            s = Socket()
            s.connect(InetSocketAddress(host, port), 600)
            s.soTimeout = 450
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val line = runCatching { reader.readLine() }.getOrNull() ?: return null
            val json = runCatching { JSONObject(line) }.getOrNull() ?: return null
            if (json.optString("type") != "announce" || json.optString("kind") == "tv") return null
            val name = json.optString("name").takeIf { it.isNotBlank() } ?: "PC ($host)"
            val os = json.optString("os").takeIf { it.isNotBlank() } ?: "Desktop"
            TvDevice.WifiPc("$host:$port", name, host, port, os)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { s?.close() }
        }
    }

    fun stopDiscovery() {
        scanJob?.cancel()
        _isScanning.value = false
    }

    fun connect(device: TvDevice.WifiPc) {
        disconnect()
        userDisconnectedPc.set(false)
        activeDevice = device
        lastConnectedPc = device
        _connectionStatus.value = ConnectionStatus.Connecting(device.name, TransportMode.WIFI_PC)

        connectJob = CoroutineScope(Dispatchers.IO).launch {
            connectTcpInternal(device, isReconnect = false)
        }
    }

    fun reconnectIfNeeded() {
        val dev = lastConnectedPc ?: return
        if (userDisconnectedPc.get()) return
        val s = socket
        if (activeDevice?.id == dev.id && s != null && !s.isClosed && s.isConnected) return
        activeDevice = dev
        if (connectJob?.isActive == true) return
        connectJob = CoroutineScope(Dispatchers.IO).launch {
            connectTcpInternal(dev, isReconnect = true)
        }
    }

    private suspend fun connectTcpInternal(device: TvDevice.WifiPc, isReconnect: Boolean) {
        val maxAttempts = if (isReconnect) 3 else 1
        var lastErr: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                val tcp = Socket()
                tcp.tcpNoDelay = true
                tcp.keepAlive = true
                runCatching {
                    tcp.receiveBufferSize = 512 * 1024
                    tcp.sendBufferSize = 512 * 1024
                }
                tcp.connect(InetSocketAddress(device.host, device.port), 5000)
                if (userDisconnectedPc.get() || activeDevice?.id != device.id) {
                    runCatching { tcp.close() }
                    return
                }
                socket = tcp
                writer = BufferedWriter(OutputStreamWriter(tcp.getOutputStream(), Charsets.UTF_8))
                lastConnectedPc = device
                _connectionStatus.value = ConnectionStatus.Connected(device)
                if (!isReconnect) refreshSharedFiles()

                pingJob?.cancel()
                pingJob = CoroutineScope(Dispatchers.IO).launch {
                    while (isActive && socket === tcp && !tcp.isClosed) {
                        delay(5000L)
                        if (socket === tcp && !tcp.isClosed) {
                            sendQueue.trySend("""{"t":"ping"}""")
                        }
                    }
                }

                val reader = BufferedReader(InputStreamReader(tcp.getInputStream(), Charsets.UTF_8))
                readerJob = CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        while (isActive && !tcp.isClosed) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) continue
                        }
                    }
                    if (socket === tcp && !userDisconnectedPc.get()) {
                        runCatching { tcp.close() }
                        delay(450L)
                        if (!userDisconnectedPc.get() && activeDevice?.id == device.id) {
                            connectTcpInternal(device, isReconnect = true)
                        } else if (socket === tcp) {
                            handleConnectionLost("PC companion closed connection")
                        }
                    }
                }
                return
            } catch (e: Exception) {
                lastErr = e
                if (attempt < maxAttempts && !userDisconnectedPc.get() && activeDevice?.id == device.id) {
                    delay(700L)
                }
            }
        }
        if (!userDisconnectedPc.get() && activeDevice?.id == device.id) {
            activeDevice = null
            _connectionStatus.value = ConnectionStatus.Error(
                message = "Cannot reach PC at ${device.host}:${device.port}. Open GPT Remote PC & allow Windows Firewall (${lastErr?.message ?: "timeout"}).",
                transport = TransportMode.WIFI_PC
            )
        }
    }

    fun disconnect() {
        userDisconnectedPc.set(true)
        lastConnectedPc = null
        connectJob?.cancel()
        connectJob = null
        readerJob?.cancel()
        readerJob = null
        pingJob?.cancel()
        pingJob = null
        stopPcScreenMirror()
        runCatching { writer?.close() }
        runCatching { socket?.close() }
        writer = null
        socket = null
        activeDevice = null
        _sharedFiles.value = emptyList()
        _connectionStatus.value = ConnectionStatus.Disconnected
    }

    fun startPcScreenMirror(onError: (String) -> Unit = {}) {
        val host = activeDevice?.host
        if (host == null) {
            onError("Connect to your PC via Wi-Fi first.")
            return
        }
        stopPcScreenMirror()
        _isMirroringPc.value = true
        mirrorJob = CoroutineScope(Dispatchers.IO).launch {
            var s: Socket? = null
            try {
                s = Socket()
                s.connect(InetSocketAddress(host, SCREEN_PORT), 4000)
                s.soTimeout = 5000
                mirrorSocket = s
                val input = DataInputStream(s.getInputStream())
                while (isActive && !s.isClosed) {
                    val frameLen = input.readInt()
                    if (frameLen <= 0 || frameLen > 6 * 1024 * 1024) break
                    val bytes = ByteArray(frameLen)
                    input.readFully(bytes)
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        _pcScreenBitmap.value = bmp
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    onError("Screen mirror stopped: ${e.message ?: "check PC app"}")
                }
            } finally {
                runCatching { s?.close() }
                mirrorSocket = null
                _isMirroringPc.value = false
            }
        }
    }

    fun stopPcScreenMirror() {
        mirrorJob?.cancel()
        mirrorJob = null
        runCatching { mirrorSocket?.close() }
        mirrorSocket = null
        _isMirroringPc.value = false
        _pcScreenBitmap.value = null
    }

    fun refreshSharedFiles(onError: (String) -> Unit = {}) {
        val host = activeDevice?.host ?: return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val conn = (URL("http://$host:$FILE_HTTP_PORT/files").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 3500
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val json = JSONObject(body)
                val arr = json.getJSONArray("files")
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        add(
                            SharedPcFile(
                                name = item.getString("name"),
                                sizeBytes = item.optLong("size", 0L),
                                modifiedMs = item.optLong("modifiedMs", 0L)
                            )
                        )
                    }
                }
            }.onSuccess { list ->
                _sharedFiles.value = list
            }.onFailure { err ->
                onError("Could not load PC files: ${err.message ?: "check PC app"}")
            }
        }
    }

    private fun sendRemoteTransferCommand(
        host: String?,
        authToken: String,
        endpoint: String,
        sessionId: String?
    ) {
        val h = host?.trim().orEmpty()
        val sid = sessionId?.trim().orEmpty()
        if (h.isEmpty() || sid.isEmpty()) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val c = (URL("http://$h:$FILE_HTTP_PORT/$endpoint?session=${URLEncoder.encode(sid, "UTF-8")}").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2000
                    readTimeout = 2000
                    if (authToken.isNotBlank()) setRequestProperty("X-Auth-Token", authToken)
                }
                c.responseCode
                c.disconnect()
            }
        }
    }

    private fun updateQueueStatusForSession(
        queueFlow: MutableStateFlow<List<TransferQueueItem>>,
        fileName: String?,
        newStatus: String
    ) {
        if (fileName.isNullOrBlank() || queueFlow.value.isEmpty()) return
        queueFlow.value = queueFlow.value.map { item ->
            if (item.fileName == fileName && (item.status == "Sending" || item.status == "Paused")) {
                item.copy(status = newStatus)
            } else {
                item
            }
        }
    }

    fun pausePcTransfer() {
        val cur = _transferProgress.value ?: return
        if (cur.isComplete) return
        pcPausedFlag.set(true)
        _transferProgress.value = cur.copy(isPaused = true, bytesPerSec = 0L)
        updateQueueStatusForSession(_pcTransferQueue, cur.fileName, "Paused")
        val sid = activePcSessionId ?: cur.transferId
        sendRemoteTransferCommand(activeDevice?.host ?: lastConnectedPc?.host, "", "transfer-pause", sid)
    }

    fun resumePcTransfer(context: Context, onComplete: (String) -> Unit) {
        val host = activeDevice?.host ?: lastConnectedPc?.host
        val sid = activePcSessionId ?: _transferProgress.value?.transferId
        if (pcTransferJob?.isActive == true) {
            pcCancelledFlag.set(false)
            pcPausedFlag.set(false)
            val cur = _transferProgress.value
            _transferProgress.value = cur?.copy(isPaused = false)
            updateQueueStatusForSession(_pcTransferQueue, cur?.fileName, "Sending")
            sendRemoteTransferCommand(host, "", "transfer-resume", sid)
            return
        }
        val up = pcPausedUpload
        if (up != null) {
            pcPausedUpload = null
            pcPausedFlag.set(false)
            pcCancelledFlag.set(false)
            sendRemoteTransferCommand(host, "", "transfer-resume", up.sessionId)
            startUploadJob(context, up.copy(checkResume = true), onComplete)
            return
        }
        val dl = pcPausedDownload
        if (dl != null) {
            pcPausedDownload = null
            pcPausedFlag.set(false)
            pcCancelledFlag.set(false)
            startDownloadJob(context, dl, onComplete)
        }
    }

    fun cancelPcTransfer(onComplete: (String) -> Unit) {
        cancelTransferInternal(
            isTv = false,
            host = activeDevice?.host ?: lastConnectedPc?.host,
            authToken = "",
            sessionId = activePcSessionId ?: _transferProgress.value?.transferId.orEmpty(),
            progressFlow = _transferProgress,
            cancelFlag = pcCancelledFlag,
            pauseFlag = pcPausedFlag,
            job = pcTransferJob,
            conn = pcHttpConn,
            pausedDownload = pcPausedDownload,
            onClearState = {
                pcTransferJob = null
                pcHttpConn = null
                pcPausedUpload = null
                pcPausedDownload = null
                activePcSessionId = null
                _pcTransferQueue.value = emptyList()
                _isTransferringFile.value = false
            },
            historyAppender = ::appendPcHistory,
            onComplete = onComplete
        )
    }

    fun pauseTvTransfer() {
        val cur = _tvTransferProgress.value ?: return
        if (cur.isComplete) return
        tvPausedFlag.set(true)
        _tvTransferProgress.value = cur.copy(isPaused = true, bytesPerSec = 0L)
        updateQueueStatusForSession(_tvTransferQueue, cur.fileName, "Paused")
        val tv = _connectedTvCompanion.value
        val sid = activeTvSessionId ?: cur.transferId
        sendRemoteTransferCommand(tv?.host, tv?.osName.orEmpty(), "transfer-pause", sid)
    }

    fun resumeTvTransfer(context: Context, onComplete: (String) -> Unit) {
        val tv = _connectedTvCompanion.value
        val sid = activeTvSessionId ?: _tvTransferProgress.value?.transferId
        if (tvTransferJob?.isActive == true) {
            tvCancelledFlag.set(false)
            tvPausedFlag.set(false)
            val cur = _tvTransferProgress.value
            _tvTransferProgress.value = cur?.copy(isPaused = false)
            updateQueueStatusForSession(_tvTransferQueue, cur?.fileName, "Sending")
            sendRemoteTransferCommand(tv?.host, tv?.osName.orEmpty(), "transfer-resume", sid)
            return
        }
        val up = tvPausedUpload
        if (up != null) {
            tvPausedUpload = null
            tvPausedFlag.set(false)
            tvCancelledFlag.set(false)
            sendRemoteTransferCommand(tv?.host, tv?.osName.orEmpty(), "transfer-resume", up.sessionId)
            startUploadJob(context, up.copy(checkResume = true), onComplete)
            return
        }
        val dl = tvPausedDownload
        if (dl != null) {
            tvPausedDownload = null
            tvPausedFlag.set(false)
            tvCancelledFlag.set(false)
            startDownloadJob(context, dl, onComplete)
        }
    }

    fun cancelTvTransfer(onComplete: (String) -> Unit) {
        val tv = _connectedTvCompanion.value
        cancelTransferInternal(
            isTv = true,
            host = tv?.host,
            authToken = tv?.osName.orEmpty(),
            sessionId = activeTvSessionId ?: _tvTransferProgress.value?.transferId.orEmpty(),
            progressFlow = _tvTransferProgress,
            cancelFlag = tvCancelledFlag,
            pauseFlag = tvPausedFlag,
            job = tvTransferJob,
            conn = tvHttpConn,
            pausedDownload = tvPausedDownload,
            onClearState = {
                tvTransferJob = null
                tvHttpConn = null
                tvPausedUpload = null
                tvPausedDownload = null
                activeTvSessionId = null
                _tvTransferQueue.value = emptyList()
            },
            historyAppender = ::appendTvHistory,
            onComplete = onComplete
        )
    }

    private fun cancelTransferInternal(
        isTv: Boolean,
        host: String?,
        authToken: String,
        sessionId: String,
        progressFlow: MutableStateFlow<TransferProgress?>,
        cancelFlag: AtomicBoolean,
        pauseFlag: AtomicBoolean,
        job: Job?,
        conn: HttpURLConnection?,
        pausedDownload: PendingDownloadSpec?,
        onClearState: () -> Unit,
        historyAppender: (TransferHistoryItem) -> Unit,
        onComplete: (String) -> Unit
    ) {
        val cur = progressFlow.value
        val jobWasActive = job?.isActive == true
        cancelFlag.set(true)
        pauseFlag.set(false)
        runCatching { conn?.disconnect() }
        if (host != null && sessionId.isNotEmpty()) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val c = (URL("http://$host:$FILE_HTTP_PORT/transfer-cancel?session=${URLEncoder.encode(sessionId, "UTF-8")}").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 2000
                        readTimeout = 2000
                        if (authToken.isNotBlank()) setRequestProperty("X-Auth-Token", authToken)
                    }
                    c.responseCode
                    c.disconnect()
                }
            }
        }
        // When the job loop is active, let it record the single-file cancel and continue queued files.
        if (jobWasActive) return

        runCatching { pausedDownload?.partFile?.delete() }
        onClearState()
        progressFlow.value = null
        cancelFlag.set(false)
        if (cur != null) {
            historyAppender(
                TransferHistoryItem(
                    id = "${if (isTv) "tv" else "pc"}_cancel_${System.nanoTime()}",
                    fileName = cur.fileName,
                    sizeBytes = cur.bytesDone,
                    isSent = cur.isUpload,
                    bytesPerSec = 0L,
                    timestampMs = System.currentTimeMillis(),
                    statusLabel = "Cancelled"
                )
            )
            onComplete("Cancelled '${cur.fileName}'.")
        }
    }

    fun uploadFile(context: Context, uri: Uri, onComplete: (String) -> Unit) =
        uploadFiles(context, listOf(uri), onComplete)

    fun uploadFiles(context: Context, uris: List<Uri>, onComplete: (String) -> Unit) {
        val host = activeDevice?.host ?: lastConnectedPc?.host
        if (host == null) {
            onComplete("Connect to your PC via Wi-Fi first.")
            return
        }
        reconnectIfNeeded()
        if (uris.isEmpty()) return
        pcPausedFlag.set(false)
        pcCancelledFlag.set(false)
        pcPausedUpload = null
        startUploadJob(
            context,
            PendingUploadSpec(
                isTv = false,
                host = host,
                authToken = "",
                uris = uris,
                startIndex = 0,
                sessionId = "pc_${System.currentTimeMillis()}",
                checkResume = false
            ),
            onComplete
        )
    }

    fun downloadFile(context: Context, fileName: String, onComplete: (String) -> Unit) {
        val host = activeDevice?.host ?: lastConnectedPc?.host
        if (host == null) {
            onComplete("Connect to your PC via Wi-Fi first.")
            return
        }
        reconnectIfNeeded()
        pcPausedFlag.set(false)
        pcCancelledFlag.set(false)
        pcPausedDownload = null
        val partFile = File(context.cacheDir, "pc_dl_${System.currentTimeMillis()}.gptpart")
        startDownloadJob(
            context,
            PendingDownloadSpec(
                isTv = false,
                host = host,
                authToken = "",
                fileName = fileName,
                partFile = partFile,
                totalBytes = 0L
            ),
            onComplete
        )
    }

    fun getConnectedTvCompanionHostAndToken(): Pair<String, String>? {
        val tv = _connectedTvCompanion.value ?: return null
        return tv.host to tv.osName
    }

    fun connectTvCompanion(host: String, name: String, token: String, onStatus: (String) -> Unit) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) return
        val dev = TvDevice.WifiPc(
            id = "$cleanHost:$DEFAULT_PORT",
            name = name.ifBlank { "Android TV ($cleanHost)" },
            host = cleanHost,
            port = DEFAULT_PORT,
            osName = token.trim()
        )
        _connectedTvCompanion.value = dev
        onStatus("Connected to TV Companion ${dev.name}")
        refreshTvFiles(onStatus)
    }

    fun disconnectTvCompanion() {
        _connectedTvCompanion.value = null
        _tvSharedFiles.value = emptyList()
        _tvTransferProgress.value = null
    }

    fun refreshTvFiles(onError: (String) -> Unit = {}) {
        val tv = _connectedTvCompanion.value ?: return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val conn = (URL("http://${tv.host}:$FILE_HTTP_PORT/files").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 3500
                    if (tv.osName.isNotBlank()) setRequestProperty("X-Auth-Token", tv.osName)
                }
                if (conn.responseCode == 401) throw IllegalStateException("Wrong TV Pair Code — scan TV QR or check code")
                if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val arr = JSONObject(body).getJSONArray("files")
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        add(
                            SharedPcFile(
                                name = item.getString("name"),
                                sizeBytes = item.optLong("size", 0L),
                                modifiedMs = item.optLong("mtime", 0L)
                            )
                        )
                    }
                }
            }.onSuccess { list ->
                _tvSharedFiles.value = list
            }.onFailure { err ->
                onError("TV Companion error: ${err.message ?: "open GPT Remote TV on TV"}")
            }
        }
    }

    fun uploadFilesToTv(context: Context, uris: List<Uri>, onComplete: (String) -> Unit) {
        val tv = _connectedTvCompanion.value
        if (tv == null) {
            onComplete("Connect to GPT Remote TV first (Scan TV or Scan QR).")
            return
        }
        if (uris.isEmpty()) return
        tvPausedFlag.set(false)
        tvCancelledFlag.set(false)
        tvPausedUpload = null
        startUploadJob(
            context,
            PendingUploadSpec(
                isTv = true,
                host = tv.host,
                authToken = tv.osName,
                uris = uris,
                startIndex = 0,
                sessionId = "tv_${System.currentTimeMillis()}"
            ),
            onComplete
        )
    }

    fun downloadFileFromTv(context: Context, fileName: String, onComplete: (String) -> Unit) {
        val tv = _connectedTvCompanion.value
        if (tv == null) {
            onComplete("Connect to GPT Remote TV first.")
            return
        }
        tvPausedFlag.set(false)
        tvCancelledFlag.set(false)
        tvPausedDownload = null
        val partFile = File(context.cacheDir, "tv_dl_${System.currentTimeMillis()}.gptpart")
        startDownloadJob(
            context,
            PendingDownloadSpec(
                isTv = true,
                host = tv.host,
                authToken = tv.osName,
                fileName = fileName,
                partFile = partFile,
                totalBytes = 0L
            ),
            onComplete
        )
    }

    fun browseTvStorage(path: String = "", onError: (String) -> Unit = {}) {
        val tv = _connectedTvCompanion.value ?: return
        CoroutineScope(Dispatchers.IO).launch {
            _isBrowsingTv.value = true
            runCatching {
                val q = URLEncoder.encode(path, "UTF-8")
                val conn = (URL("http://${tv.host}:$FILE_HTTP_PORT/browse?path=$q").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 6000
                    if (tv.osName.isNotBlank()) setRequestProperty("X-Auth-Token", tv.osName)
                }
                if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val obj = JSONObject(body)
                val curPath = obj.optString("path", path)
                val arr = obj.getJSONArray("entries")
                val entries = buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        add(
                            TvBrowseEntry(
                                name = item.getString("name"),
                                remotePath = item.optString("path", item.getString("name")),
                                isDir = item.optBoolean("is_dir", false),
                                sizeBytes = item.optLong("size", 0L),
                                modifiedMs = item.optLong("mtime", 0L),
                                isApk = item.optString("name").lowercase().endsWith(".apk")
                            )
                        )
                    }
                }
                curPath to entries
            }.onSuccess { (curPath, entries) ->
                _tvBrowsePath.value = curPath
                _tvBrowseEntries.value = entries
                _isBrowsingTv.value = false
            }.onFailure { err ->
                _isBrowsingTv.value = false
                onError(err.message ?: "Could not browse TV storage")
            }
        }
    }

    fun loadTvInstalledApps(onError: (String) -> Unit = {}) {
        val tv = _connectedTvCompanion.value ?: return
        CoroutineScope(Dispatchers.IO).launch {
            _isBrowsingTv.value = true
            runCatching {
                val conn = (URL("http://${tv.host}:$FILE_HTTP_PORT/tv-apps").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 8000
                    if (tv.osName.isNotBlank()) setRequestProperty("X-Auth-Token", tv.osName)
                }
                if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val arr = JSONObject(body).getJSONArray("apps")
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val pkg = item.optString("package", "")
                        val label = item.optString("name", pkg)
                        val apkName = "${label.replace(Regex("[\\\\/:*?\"<>|]"), "_")}.apk"
                        add(
                            TvBrowseEntry(
                                name = apkName,
                                remotePath = item.optString("path", ""),
                                isDir = false,
                                sizeBytes = item.optLong("size", 0L),
                                isApk = true,
                                packageName = pkg
                            )
                        )
                    }
                }
            }.onSuccess { apps ->
                _tvInstalledApps.value = apps
                _isBrowsingTv.value = false
            }.onFailure { err ->
                _isBrowsingTv.value = false
                onError(err.message ?: "Could not load TV apps")
            }
        }
    }

    fun downloadTvEntries(context: Context, entries: List<TvBrowseEntry>, onComplete: (String) -> Unit) {
        val tv = _connectedTvCompanion.value
        if (tv == null) {
            onComplete("Connect to GPT Remote TV first.")
            return
        }
        val files = entries.filter { !it.isDir }
        if (files.isEmpty()) return
        tvPausedFlag.set(false)
        tvCancelledFlag.set(false)
        tvPausedDownload = null
        CoroutineScope(Dispatchers.IO).launch {
            var count = 0
            for (entry in files) {
                if (tvCancelledFlag.get()) break
                val qParam = if (entry.packageName.isNotBlank()) {
                    "pkg=${URLEncoder.encode(entry.packageName, "UTF-8")}"
                } else {
                    "path=${URLEncoder.encode(entry.remotePath, "UTF-8")}"
                }
                val partFile = File(context.cacheDir, "tv_dl_${System.nanoTime()}.gptpart")
                val spec = PendingDownloadSpec(
                    isTv = true,
                    host = tv.host,
                    authToken = tv.osName,
                    fileName = entry.name,
                    partFile = partFile,
                    totalBytes = entry.sizeBytes,
                    queryOverride = qParam
                )
                downloadSingleSync(context, spec, onComplete)
                count++
            }
            if (count > 1) {
                onComplete("Downloaded $count item(s) to ${DownloadLocationManager.getDisplayLabel(context)}")
            }
        }
    }

    private suspend fun downloadSingleSync(context: Context, spec: PendingDownloadSpec, onComplete: (String) -> Unit) {
        startDownloadJob(context, spec, onComplete)
        while (tvTransferJob?.isActive == true) {
            delay(150L)
        }
    }

    private fun startUploadJob(context: Context, spec: PendingUploadSpec, onComplete: (String) -> Unit) {
        val progressFlow = if (spec.isTv) _tvTransferProgress else _transferProgress
        val queueFlow = if (spec.isTv) _tvTransferQueue else _pcTransferQueue
        val cancelFlag = if (spec.isTv) tvCancelledFlag else pcCancelledFlag
        val pauseFlag = if (spec.isTv) tvPausedFlag else pcPausedFlag
        val job = CoroutineScope(Dispatchers.IO).launch {
            if (!spec.isTv) _isTransferringFile.value = true
            var count = 0
            var cancelledCount = 0
            var lastSaved = ""
            val queueItems = (spec.startIndex until spec.uris.size).mapIndexed { qIdx, origIdx ->
                val u = spec.uris[origIdx]
                TransferQueueItem(
                    id = "q_${spec.sessionId}_$qIdx",
                    fileName = resolveFileName(context, u),
                    sizeBytes = resolveFileSize(context, u).coerceAtLeast(0L),
                    status = if (qIdx == 0) "Sending" else "Queued",
                    localUriString = u.toString()
                )
            }.toMutableList()
            queueFlow.value = queueItems.toList()
            TransferKeepAliveService.onTransferStarted(context, "Sending files")
            try {
                val resolver = context.contentResolver
                for (idx in spec.startIndex until spec.uris.size) {
                    val relIdx = idx - spec.startIndex
                    val uri = spec.uris[idx]
                    val filename = queueItems.getOrNull(relIdx)?.fileName ?: resolveFileName(context, uri)
                    val size = resolveFileSize(context, uri)
                    val sessionId = if (idx == spec.startIndex) spec.sessionId else "${if (spec.isTv) "tv" else "pc"}_${System.currentTimeMillis()}_$idx"
                    if (spec.isTv) activeTvSessionId = sessionId else activePcSessionId = sessionId
                    if (relIdx in queueItems.indices) {
                        queueItems[relIdx] = queueItems[relIdx].copy(
                            status = if (pauseFlag.get()) "Paused" else "Sending"
                        )
                        queueFlow.value = queueItems.toList()
                    }

                    var sent = 0L
                    var activeMs = 0L
                    var lastSliceMs = System.currentTimeMillis()
                    var uploadedThisConn = 0L
                    var lastEmit = lastSliceMs
                    var fatalError = false

                    val controlPoller = CoroutineScope(Dispatchers.IO).launch {
                        while (isActive && !cancelFlag.get()) {
                            delay(420L)
                            if (cancelFlag.get()) break
                            val ctrl = runCatching {
                                val u = "http://${spec.host}:$FILE_HTTP_PORT/transfer-control?session=${URLEncoder.encode(sessionId, "UTF-8")}"
                                val c = (URL(u).openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 1500
                                    readTimeout = 1500
                                    if (spec.authToken.isNotBlank()) setRequestProperty("X-Auth-Token", spec.authToken)
                                }
                                val txt = c.inputStream.bufferedReader().use { it.readText() }
                                c.disconnect()
                                JSONObject(txt).optString("action", "none")
                            }.getOrNull() ?: continue
                            when (ctrl) {
                                "pause" -> if (!pauseFlag.get()) {
                                    pauseFlag.set(true)
                                    progressFlow.value = progressFlow.value?.copy(isPaused = true, bytesPerSec = 0L)
                                    if (relIdx in queueItems.indices) {
                                        queueItems[relIdx] = queueItems[relIdx].copy(status = "Paused")
                                        queueFlow.value = queueItems.toList()
                                    }
                                }
                                "resume" -> if (pauseFlag.get()) {
                                    pauseFlag.set(false)
                                    progressFlow.value = progressFlow.value?.copy(isPaused = false)
                                    if (relIdx in queueItems.indices) {
                                        queueItems[relIdx] = queueItems[relIdx].copy(status = "Sending")
                                        queueFlow.value = queueItems.toList()
                                    }
                                }
                                "cancel" -> {
                                    cancelFlag.set(true)
                                    runCatching { (if (spec.isTv) tvHttpConn else pcHttpConn)?.disconnect() }
                                    break
                                }
                            }
                        }
                    }

                    try {
                        val remoteOffset = if (spec.checkResume && idx == spec.startIndex) {
                            runCatching {
                                val stUrl = "http://${spec.host}:$FILE_HTTP_PORT/upload-status?session=${URLEncoder.encode(sessionId, "UTF-8")}"
                                val stConn = (URL(stUrl).openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 2500
                                    readTimeout = 2500
                                    if (spec.authToken.isNotBlank()) setRequestProperty("X-Auth-Token", spec.authToken)
                                }
                                val txt = stConn.inputStream.bufferedReader().use { it.readText() }
                                stConn.disconnect()
                                JSONObject(txt).optLong("bytes", 0L).let { off ->
                                    if (size > 0) off.coerceIn(0L, size) else off.coerceAtLeast(0L)
                                }
                            }.getOrDefault(0L)
                        } else {
                            0L
                        }

                        val remainingBytes = if (size > 0) (size - remoteOffset).coerceAtLeast(0L) else -1L
                        sent = remoteOffset
                        lastSliceMs = System.currentTimeMillis()
                        lastEmit = lastSliceMs
                        progressFlow.value = TransferProgress(
                            fileName = filename,
                            bytesDone = sent,
                            totalBytes = maxOf(size.coerceAtLeast(0L), sent),
                            isUpload = true,
                            isPaused = pauseFlag.get(),
                            bytesPerSec = 0L,
                            transferId = sessionId
                        )

                        val encodedName = URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
                        val uploadUrl = "http://${spec.host}:$FILE_HTTP_PORT/upload?name=$encodedName&session=${URLEncoder.encode(sessionId, "UTF-8")}&offset=$remoteOffset&total=$size"
                        val conn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            connectTimeout = 5000
                            readTimeout = 3_600_000
                            doOutput = true
                            setRequestProperty("X-Filename", encodedName)
                            setRequestProperty("Connection", "close")
                            if (spec.authToken.isNotBlank()) setRequestProperty("X-Auth-Token", spec.authToken)
                            if (remainingBytes >= 0) setFixedLengthStreamingMode(remainingBytes) else setChunkedStreamingMode(TRANSFER_BUF)
                        }
                        if (spec.isTv) tvHttpConn = conn else pcHttpConn = conn

                        val buf = ByteArray(TRANSFER_BUF)
                        resolver.openInputStream(uri)?.use { input ->
                            if (remoteOffset > 0L) skipInputBytes(input, remoteOffset)
                            BufferedOutputStream(conn.outputStream, TRANSFER_BUF).use { out ->
                                while (true) {
                                    if (cancelFlag.get()) throw IllegalStateException("Cancelled by user")
                                    if (pauseFlag.get()) {
                                        val nowPause = System.currentTimeMillis()
                                        activeMs += (nowPause - lastSliceMs).coerceAtLeast(0L)
                                        while (pauseFlag.get() && !cancelFlag.get()) {
                                            delay(80L)
                                        }
                                        lastSliceMs = System.currentTimeMillis()
                                        if (cancelFlag.get()) throw IllegalStateException("Cancelled by user")
                                    }
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                    sent += n
                                    uploadedThisConn += n
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmit >= 220L || (size > 0 && sent >= size)) {
                                        activeMs += (now - lastSliceMs).coerceAtLeast(0L)
                                        lastSliceMs = now
                                        lastEmit = now
                                        val spd = (uploadedThisConn * 1000L) / max(1L, activeMs)
                                        progressFlow.value = TransferProgress(
                                            fileName = filename,
                                            bytesDone = sent,
                                            totalBytes = maxOf(size, sent),
                                            isUpload = true,
                                            isPaused = pauseFlag.get(),
                                            bytesPerSec = if (pauseFlag.get()) 0L else spd,
                                            transferId = sessionId
                                        )
                                    }
                                }
                                out.flush()
                            }
                        } ?: throw IllegalStateException("Cannot read selected file $filename")

                        if (cancelFlag.get()) throw IllegalStateException("Cancelled by user")

                        val code = conn.responseCode
                        val resp = runCatching { conn.inputStream.bufferedReader().use { it.readText() } }.getOrDefault("{}")
                        conn.disconnect()
                        if (spec.isTv) tvHttpConn = null else pcHttpConn = null
                        if (code !in 200..299) {
                            throw IllegalStateException("Upload failed (HTTP $code)")
                        }
                        val respJson = runCatching { JSONObject(resp) }.getOrNull()
                        if (respJson?.optBoolean("cancelled") == true) {
                            cancelFlag.set(true)
                            throw IllegalStateException("Cancelled on receiver")
                        }
                        val savedAs = respJson?.optString("savedAs")?.takeIf { it.isNotBlank() }
                            ?: respJson?.optString("name")?.takeIf { it.isNotBlank() }
                            ?: filename
                        lastSaved = savedAs
                        val finalActiveMs = activeMs + (System.currentTimeMillis() - lastSliceMs).coerceAtLeast(0L)
                        val finalSpd = (uploadedThisConn * 1000L) / max(1L, finalActiveMs)
                        progressFlow.value = TransferProgress(
                            fileName = savedAs,
                            bytesDone = maxOf(size, sent),
                            totalBytes = maxOf(size, sent),
                            isUpload = true,
                            isComplete = true,
                            bytesPerSec = finalSpd,
                            transferId = sessionId
                        )
                        if (relIdx in queueItems.indices) {
                            queueItems[relIdx] = queueItems[relIdx].copy(fileName = savedAs, status = "Sent")
                            queueFlow.value = queueItems.toList()
                        }
                        val item = TransferHistoryItem(
                            id = "${if (spec.isTv) "tv" else "pc"}_up_${System.nanoTime()}",
                            fileName = savedAs,
                            sizeBytes = maxOf(size, sent),
                            isSent = true,
                            bytesPerSec = finalSpd,
                            timestampMs = System.currentTimeMillis(),
                            localUriString = uri.toString(),
                            statusLabel = "Sent"
                        )
                        if (spec.isTv) appendTvHistory(item) else appendPcHistory(item)
                        count++
                    } catch (e: Exception) {
                        if (spec.isTv) {
                            runCatching { tvHttpConn?.disconnect() }
                            tvHttpConn = null
                        } else {
                            runCatching { pcHttpConn?.disconnect() }
                            pcHttpConn = null
                        }
                        if (cancelFlag.compareAndSet(true, false)) {
                            pauseFlag.set(false)
                            if (relIdx in queueItems.indices) {
                                queueItems[relIdx] = queueItems[relIdx].copy(status = "Cancelled")
                                queueFlow.value = queueItems.toList()
                            }
                            val cancelItem = TransferHistoryItem(
                                id = "${if (spec.isTv) "tv" else "pc"}_cancel_${System.nanoTime()}",
                                fileName = filename,
                                sizeBytes = sent,
                                isSent = true,
                                bytesPerSec = 0L,
                                timestampMs = System.currentTimeMillis(),
                                localUriString = uri.toString(),
                                statusLabel = "Cancelled"
                            )
                            if (spec.isTv) appendTvHistory(cancelItem) else appendPcHistory(cancelItem)
                            cancelledCount++
                            onComplete("Cancelled '$filename'.")
                        } else {
                            if (relIdx in queueItems.indices) {
                                queueItems[relIdx] = queueItems[relIdx].copy(status = "Failed")
                                queueFlow.value = queueItems.toList()
                            }
                            val failItem = TransferHistoryItem(
                                id = "${if (spec.isTv) "tv" else "pc"}_fail_${System.nanoTime()}",
                                fileName = filename,
                                sizeBytes = sent,
                                isSent = true,
                                bytesPerSec = 0L,
                                timestampMs = System.currentTimeMillis(),
                                localUriString = uri.toString(),
                                statusLabel = "Failed"
                            )
                            if (spec.isTv) appendTvHistory(failItem) else appendPcHistory(failItem)
                            progressFlow.value = null
                            onComplete("Transfer failed: ${e.message ?: "error"}")
                            fatalError = true
                        }
                    } finally {
                        controlPoller.cancel()
                    }
                    if (fatalError) break
                }
                if (count > 0) {
                    if (spec.isTv) refreshTvFiles() else refreshSharedFiles()
                    val destLabel = if (spec.isTv) (_connectedTvCompanion.value?.name ?: "TV") else "PC (Downloads/GptRemote)"
                    onComplete(
                        if (count == 1) "Sent '$lastSaved' to $destLabel."
                        else "Sent $count file(s) to $destLabel."
                    )
                    delay(1200)
                }
                progressFlow.value = null
            } finally {
                cancelFlag.set(false)
                pauseFlag.set(false)
                queueFlow.value = emptyList()
                if (spec.isTv) {
                    tvPausedUpload = null
                    tvHttpConn = null
                    activeTvSessionId = null
                    if (tvTransferJob === coroutineContext[Job]) tvTransferJob = null
                } else {
                    pcPausedUpload = null
                    pcHttpConn = null
                    activePcSessionId = null
                    _isTransferringFile.value = false
                    if (pcTransferJob === coroutineContext[Job]) pcTransferJob = null
                }
                TransferKeepAliveService.onTransferFinished(context)
            }
        }
        if (spec.isTv) tvTransferJob = job else pcTransferJob = job
    }

    private fun startDownloadJob(context: Context, spec: PendingDownloadSpec, onComplete: (String) -> Unit) {
        val progressFlow = if (spec.isTv) _tvTransferProgress else _transferProgress
        val cancelFlag = if (spec.isTv) tvCancelledFlag else pcCancelledFlag
        val pauseFlag = if (spec.isTv) tvPausedFlag else pcPausedFlag
        val job = CoroutineScope(Dispatchers.IO).launch {
            if (!spec.isTv) _isTransferringFile.value = true
            TransferKeepAliveService.onTransferStarted(context, "Downloading ${spec.fileName}")
            var done = if (spec.partFile.exists()) spec.partFile.length() else 0L
            val sid = spec.partFile.nameWithoutExtension
            if (spec.isTv) activeTvSessionId = sid else activePcSessionId = sid
            try {
                val query = spec.queryOverride ?: "name=${URLEncoder.encode(spec.fileName, "UTF-8")}"
                val conn = (URL("http://${spec.host}:$FILE_HTTP_PORT/download?$query").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 3_600_000
                    if (spec.authToken.isNotBlank()) setRequestProperty("X-Auth-Token", spec.authToken)
                    if (done > 0L) setRequestProperty("Range", "bytes=$done-")
                }
                if (spec.isTv) tvHttpConn = conn else pcHttpConn = conn
                if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
                val respLen = conn.contentLengthLong.coerceAtLeast(0L)
                val total = if (conn.responseCode == 206 && spec.totalBytes > 0L) spec.totalBytes else maxOf(spec.totalBytes, done + respLen)
                var activeMs = 0L
                var lastSliceMs = System.currentTimeMillis()
                var dlThisConn = 0L
                var lastEmit = lastSliceMs
                progressFlow.value = TransferProgress(spec.fileName, done, total, isUpload = false, isPaused = pauseFlag.get(), bytesPerSec = 0L, transferId = sid)

                val buf = ByteArray(TRANSFER_BUF)
                BufferedInputStream(conn.inputStream, TRANSFER_BUF).use { input ->
                    val appendMode = done > 0L && conn.responseCode == 206
                    if (!appendMode) done = 0L
                    FileOutputStream(spec.partFile, appendMode).use { out ->
                        while (true) {
                            if (cancelFlag.get()) throw IllegalStateException("Cancelled by user")
                            if (pauseFlag.get()) {
                                val nowPause = System.currentTimeMillis()
                                activeMs += (nowPause - lastSliceMs).coerceAtLeast(0L)
                                while (pauseFlag.get() && !cancelFlag.get()) {
                                    delay(80L)
                                }
                                lastSliceMs = System.currentTimeMillis()
                                if (cancelFlag.get()) throw IllegalStateException("Cancelled by user")
                            }
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            dlThisConn += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 220L || (total > 0 && done >= total)) {
                                activeMs += (now - lastSliceMs).coerceAtLeast(0L)
                                lastSliceMs = now
                                lastEmit = now
                                val spd = (dlThisConn * 1000L) / max(1L, activeMs)
                                progressFlow.value = TransferProgress(
                                    spec.fileName,
                                    done,
                                    maxOf(total, done),
                                    isUpload = false,
                                    isPaused = pauseFlag.get(),
                                    bytesPerSec = if (pauseFlag.get()) 0L else spd,
                                    transferId = sid
                                )
                            }
                        }
                    }
                }
                conn.disconnect()
                if (spec.isTv) tvHttpConn = null else pcHttpConn = null

                val savedUriStr = savePartFileToDownloads(context, spec.fileName, spec.partFile)
                runCatching { spec.partFile.delete() }
                val finalSize = maxOf(total, done)
                val finalActiveMs = activeMs + (System.currentTimeMillis() - lastSliceMs).coerceAtLeast(0L)
                val finalSpd = (dlThisConn * 1000L) / max(1L, finalActiveMs)
                progressFlow.value = TransferProgress(
                    fileName = spec.fileName,
                    bytesDone = finalSize,
                    totalBytes = finalSize,
                    isUpload = false,
                    isComplete = true,
                    bytesPerSec = finalSpd,
                    transferId = sid
                )
                val item = TransferHistoryItem(
                    id = "${if (spec.isTv) "tv" else "pc"}_dl_${System.nanoTime()}",
                    fileName = spec.fileName,
                    sizeBytes = finalSize,
                    isSent = false,
                    bytesPerSec = finalSpd,
                    timestampMs = System.currentTimeMillis(),
                    localUriString = savedUriStr,
                    statusLabel = "Received"
                )
                if (spec.isTv) appendTvHistory(item) else appendPcHistory(item)
                val fromLabel = if (spec.isTv) "TV" else "PC"
                onComplete("Saved '${spec.fileName}' from $fromLabel to ${DownloadLocationManager.getDisplayLabel(context)}.")
                delay(1200)
                progressFlow.value = null
            } catch (e: Exception) {
                if (spec.isTv) {
                    runCatching { tvHttpConn?.disconnect() }
                    tvHttpConn = null
                } else {
                    runCatching { pcHttpConn?.disconnect() }
                    pcHttpConn = null
                }
                runCatching { spec.partFile.delete() }
                if (cancelFlag.compareAndSet(true, false)) {
                    val cancelItem = TransferHistoryItem(
                        id = "${if (spec.isTv) "tv" else "pc"}_dl_cancel_${System.nanoTime()}",
                        fileName = spec.fileName,
                        sizeBytes = done,
                        isSent = false,
                        bytesPerSec = 0L,
                        timestampMs = System.currentTimeMillis(),
                        statusLabel = "Cancelled"
                    )
                    if (spec.isTv) appendTvHistory(cancelItem) else appendPcHistory(cancelItem)
                    progressFlow.value = null
                    onComplete("Cancelled '${spec.fileName}'.")
                } else {
                    val failItem = TransferHistoryItem(
                        id = "${if (spec.isTv) "tv" else "pc"}_dl_fail_${System.nanoTime()}",
                        fileName = spec.fileName,
                        sizeBytes = done,
                        isSent = false,
                        bytesPerSec = 0L,
                        timestampMs = System.currentTimeMillis(),
                        statusLabel = "Failed"
                    )
                    if (spec.isTv) appendTvHistory(failItem) else appendPcHistory(failItem)
                    progressFlow.value = null
                    onComplete("Download failed: ${e.message ?: "error"}")
                }
            } finally {
                cancelFlag.set(false)
                pauseFlag.set(false)
                if (spec.isTv) {
                    tvPausedDownload = null
                    tvHttpConn = null
                    activeTvSessionId = null
                    if (tvTransferJob === coroutineContext[Job]) tvTransferJob = null
                } else {
                    pcPausedDownload = null
                    pcHttpConn = null
                    activePcSessionId = null
                    _isTransferringFile.value = false
                    if (pcTransferJob === coroutineContext[Job]) pcTransferJob = null
                }
                TransferKeepAliveService.onTransferFinished(context)
            }
        }
        if (spec.isTv) tvTransferJob = job else pcTransferJob = job
    }

    private fun savePartFileToDownloads(context: Context, fileName: String, partFile: File): String? =
        DownloadLocationManager.savePartFile(context, fileName, partFile)

    private fun skipInputBytes(inp: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val scratch = ByteArray(32768)
        while (remaining > 0L) {
            val skipped = inp.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = inp.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
                if (r <= 0) break
                remaining -= r
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "shared_file.bin"
    }

    private fun resolveFileSize(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) return cursor.getLong(idx)
            }
        }
        return -1L
    }

    fun sendMouseMove(dx: Int, dy: Int, wheel: Int = 0) {
        if (writer == null) return
        if (dx != 0) pendingDx.addAndGet(dx)
        if (dy != 0) pendingDy.addAndGet(dy)
        if (wheel != 0) pendingWheel.addAndGet(wheel)
    }

    fun sendTapAbs(nx: Float, ny: Float) {
        if (writer == null) return
        sendQueue.trySend(
            JSONObject()
                .put("t", "tap_abs")
                .put("nx", nx.toDouble())
                .put("ny", ny.toDouble())
                .toString()
        )
    }

    fun sendMoveAbs(nx: Float, ny: Float) {
        if (writer == null) return
        sendQueue.trySend(
            JSONObject()
                .put("t", "move_abs")
                .put("nx", nx.toDouble())
                .put("ny", ny.toDouble())
                .toString()
        )
    }

    fun sendMouseClick(button: MouseButton) {
        if (writer == null) return
        val btnName = when (button) {
            MouseButton.LEFT -> "left"
            MouseButton.RIGHT -> "right"
            MouseButton.MIDDLE -> "middle"
        }
        sendQueue.trySend(JSONObject().put("t", "click").put("btn", btnName).toString())
    }

    fun sendButton(button: RemoteButton) {
        if (writer == null) return
        val code = buttonToPcKeyName(button) ?: return
        sendQueue.trySend(JSONObject().put("t", "key").put("code", code).toString())
    }

    fun sendText(text: String) {
        if (writer == null || text.isEmpty()) return
        sendQueue.trySend(JSONObject().put("t", "text").put("s", text).toString())
    }

    fun launchApp(appKey: String) {
        if (writer == null || appKey.isBlank()) return
        sendQueue.trySend(JSONObject().put("t", "launch").put("app", appKey).toString())
    }

    fun closeApp(appKey: String) {
        if (writer == null || appKey.isBlank()) return
        sendQueue.trySend(JSONObject().put("t", "close_app").put("app", appKey).toString())
    }

    private fun handleConnectionLost(reason: String?) {
        if (activeDevice != null) {
            stopPcScreenMirror()
            runCatching { writer?.close() }
            runCatching { socket?.close() }
            writer = null
            socket = null
            activeDevice = null
            _connectionStatus.value = ConnectionStatus.Error(
                message = "PC connection closed: ${reason ?: "disconnected"}",
                transport = TransportMode.WIFI_PC
            )
        }
    }

    fun release() {
        stopDiscovery()
        disconnect()
        mouseTickerJob?.cancel()
        senderJob?.cancel()
        sendQueue.close()
        networkExecutor.shutdownNow()
    }

    companion object {
        const val DEFAULT_PORT = 58765
        const val DISCOVERY_PORT = 58766
        const val TV_BEACON_PORT = 58769
        const val SCREEN_PORT = 58767
        const val FILE_HTTP_PORT = 58768
        const val DISCOVER_MAGIC = "GPT_REMOTE_DISCOVER_V1"
        private const val TRANSFER_BUF = 2 * 1024 * 1024

        fun buttonToPcKeyName(button: RemoteButton): String? = when (button) {
            RemoteButton.DPAD_UP -> "up"
            RemoteButton.DPAD_DOWN -> "down"
            RemoteButton.DPAD_LEFT -> "left"
            RemoteButton.DPAD_RIGHT -> "right"
            RemoteButton.DPAD_CENTER, RemoteButton.ENTER -> "enter"
            RemoteButton.BACK, RemoteButton.ESCAPE -> "esc"
            RemoteButton.HOME, RemoteButton.PC_WIN_KEY -> "win"
            RemoteButton.MENU -> "menu"
            RemoteButton.VOLUME_UP -> "vol_up"
            RemoteButton.VOLUME_DOWN -> "vol_down"
            RemoteButton.MUTE -> "mute"
            RemoteButton.MEDIA_PLAY_PAUSE -> "play_pause"
            RemoteButton.MEDIA_NEXT -> "next"
            RemoteButton.MEDIA_PREVIOUS -> "prev"
            RemoteButton.MEDIA_STOP -> "stop"
            RemoteButton.BACKSPACE -> "backspace"
            RemoteButton.TAB -> "tab"
            RemoteButton.PC_ALT_TAB -> "alt_tab"
            RemoteButton.PC_COPY -> "copy"
            RemoteButton.PC_PASTE -> "paste"
            RemoteButton.PC_SHOW_DESKTOP -> "desktop"
            RemoteButton.SETTINGS -> "settings"
            RemoteButton.SEARCH -> "search"
            RemoteButton.POWER -> "lock"
            RemoteButton.CHANNEL_UP -> "page_up"
            RemoteButton.CHANNEL_DOWN -> "page_down"
            RemoteButton.DIGIT_0 -> "0"
            RemoteButton.DIGIT_1 -> "1"
            RemoteButton.DIGIT_2 -> "2"
            RemoteButton.DIGIT_3 -> "3"
            RemoteButton.DIGIT_4 -> "4"
            RemoteButton.DIGIT_5 -> "5"
            RemoteButton.DIGIT_6 -> "6"
            RemoteButton.DIGIT_7 -> "7"
            RemoteButton.DIGIT_8 -> "8"
            RemoteButton.DIGIT_9 -> "9"
            RemoteButton.TV_INPUT,
            RemoteButton.GUIDE,
            RemoteButton.INFO,
            RemoteButton.BASS_UP,
            RemoteButton.BASS_DOWN,
            RemoteButton.EQ_MODE,
            RemoteButton.KEYSTONE -> null
        }
    }
}
