package com.gptremote.mitv.wifi

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

enum class BulbProtocol {
    PHILIPS_WIZ,
    YEELIGHT,
    TUYA_LAN,
    BLE_LIGHT
}

enum class BulbDynamicEffect(val label: String) {
    STATIC("Static"),
    FLASH("Flash"),
    BREATH("Breath")
}

data class BulbSceneConfig(
    val id: String,
    val label: String,
    val isWhiteTab: Boolean,
    val effect: BulbDynamicEffect = BulbDynamicEffect.STATIC,
    val speedPct: Int = 70,
    val colors: List<Triple<Int, Int, Int>> = listOf(Triple(255, 160, 80)),
    val brightnessPct: Int = 85,
    val tempKelvin: Int = 4000,
    val irKey: String = "bulb_warm"
)

data class BulbScheduleItem(
    val id: String = UUID.randomUUID().toString(),
    val hour24: Int,
    val minute: Int,
    val turnOn: Boolean,
    val daysMask: Int, // 0 = Once, 0b1111111 (127) = Everyday, bits 0..6 = Sun..Sat
    val enabled: Boolean = true
) {
    fun formatTime(): String {
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, minute, amPm)
    }

    fun formatCycle(): String {
        return when (daysMask) {
            0 -> "Once"
            127 -> "Everyday"
            else -> {
                val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                (0..6).filter { (daysMask and (1 shl it)) != 0 }.joinToString(", ") { names[it] }
                    .ifEmpty { "Once" }
            }
        }
    }
}

data class DiscoveredSmartBulb(
    val host: String,
    val name: String,
    val protocol: BulbProtocol,
    val isBle: Boolean = false,
    val deviceId: String = ""
)

/**
 * Multi-protocol Smart Bulb discovery & controller supporting:
 * - Philips WiZ (UDP 38899)
 * - Mi / Yeelight (SSDP 239.255.255.250:1982 + TCP 55443)
 * - Tuya / Wipro / Syska / Havells Smart Bulbs (LAN UDP 6666 / 6667 beacons)
 * - Bluetooth LE Smart Bulbs (BluetoothLeScanner)
 */
class SmartBulbClient(
    context: Context
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences("gpt_smart_bulbs", Context.MODE_PRIVATE)
    private val cloudSyncPrefs = appContext.getSharedPreferences("smart_bulb_prefs", Context.MODE_PRIVATE)
    private val seqCounter = AtomicInteger(1)
    private var sceneLoopJob: Job? = null
    private var sleepTimerJob: Job? = null

    @Volatile private var lastColourRgb: Triple<Int, Int, Int>? = null
    @Volatile private var lastModeIsWhite: Boolean = false
    @Volatile private var lastBrightnessPct: Int = 100

    private val _bulbs = MutableStateFlow<List<DiscoveredSmartBulb>>(emptyList())
    val bulbs: StateFlow<List<DiscoveredSmartBulb>> = _bulbs.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _connectedBulb = MutableStateFlow<DiscoveredSmartBulb?>(null)
    val connectedBulb: StateFlow<DiscoveredSmartBulb?> = _connectedBulb.asStateFlow()

    private val _sleepRemainingSeconds = MutableStateFlow(0)
    val sleepRemainingSeconds: StateFlow<Int> = _sleepRemainingSeconds.asStateFlow()

    private val _schedules = MutableStateFlow<List<BulbScheduleItem>>(emptyList())
    val schedules: StateFlow<List<BulbScheduleItem>> = _schedules.asStateFlow()

    private var lastTriggeredScheduleMinute: String = ""

    init {
        seedDefaultTuyaKey()
        _schedules.value = loadSchedulesFromPrefs()
        startScheduleWatcherLoop()
    }

    private fun seedDefaultTuyaKey() {
        val defaultId = "03050620dc4f22af831f"
        val defaultKey = "7:c)sGgk1;(ve|R1"
        val known = prefs.getStringSet("tuya_known_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        var changed = false
        if (!known.contains(defaultId)) {
            known.add(defaultId)
            changed = true
        }
        val editor = prefs.edit()
        if (prefs.getString("key_$defaultId", "").isNullOrEmpty()) {
            editor.putString("key_$defaultId", defaultKey)
            changed = true
        }
        if (changed) {
            editor.putStringSet("tuya_known_ids", known).apply()
        } else {
            editor.apply()
        }
    }

    @SuppressLint("MissingPermission")
    fun discoverBulbs() {
        scope.launch {
            _isScanning.value = true
            val found = LinkedHashMap<String, DiscoveredSmartBulb>()
            fun publish() {
                synchronized(found) {
                    _bulbs.value = found.values.toList()
                }
            }
            fun putBulb(key: String, bulb: DiscoveredSmartBulb) {
                synchronized(found) {
                    found[key] = bulb
                }
                publish()
            }

            try {
                coroutineScope {
                    // 1. Philips WiZ UDP broadcast probe on 38899 (+ subnet broadcast fallback)
                    launch {
                        var udp: DatagramSocket? = null
                        try {
                            udp = DatagramSocket().apply {
                                broadcast = true
                                soTimeout = 500
                            }
                            val wizProbe = """{"method":"getPilot","params":{}}""".toByteArray(Charsets.UTF_8)
                            val bcasts = collectBroadcastAddresses()
                            for (addr in bcasts) {
                                runCatching { udp.send(DatagramPacket(wizProbe, wizProbe.size, addr, 38899)) }
                            }
                            val deadline = System.currentTimeMillis() + 2600L
                            val buf = ByteArray(1024)
                            while (System.currentTimeMillis() < deadline) {
                                try {
                                    val p = DatagramPacket(buf, buf.size)
                                    udp.receive(p)
                                    val host = p.address.hostAddress ?: continue
                                    val txt = String(p.data, 0, p.length, Charsets.UTF_8)
                                    if (txt.contains("result") || txt.contains("mac")) {
                                        putBulb(host, DiscoveredSmartBulb(host, "WiZ Bulb ($host)", BulbProtocol.PHILIPS_WIZ))
                                    }
                                } catch (_: SocketTimeoutException) {
                                }
                            }
                        } catch (_: Exception) {
                        } finally {
                            runCatching { udp?.close() }
                        }
                    }

                    // 2. Mi / Yeelight SSDP multicast probe on 239.255.255.250:1982
                    launch {
                        var ssdp: DatagramSocket? = null
                        try {
                            ssdp = DatagramSocket().apply { soTimeout = 500 }
                            val msg = (
                                "M-SEARCH * HTTP/1.1\r\n" +
                                    "HOST: 239.255.255.250:1982\r\n" +
                                    "MAN: \"ssdp:discover\"\r\n" +
                                    "ST: wifi_bulb\r\n\r\n"
                                ).toByteArray(Charsets.UTF_8)
                            runCatching {
                                ssdp.send(DatagramPacket(msg, msg.size, InetAddress.getByName("239.255.255.250"), 1982))
                            }
                            val deadline = System.currentTimeMillis() + 2600L
                            val buf = ByteArray(2048)
                            while (System.currentTimeMillis() < deadline) {
                                try {
                                    val p = DatagramPacket(buf, buf.size)
                                    ssdp.receive(p)
                                    val host = p.address.hostAddress ?: continue
                                    val txt = String(p.data, 0, p.length, Charsets.UTF_8)
                                    if (txt.contains("yeelight", ignoreCase = true) || txt.contains("wifi_bulb", ignoreCase = true)) {
                                        putBulb(host, DiscoveredSmartBulb(host, "Yeelight / Mi Bulb ($host)", BulbProtocol.YEELIGHT))
                                    }
                                } catch (_: SocketTimeoutException) {
                                }
                            }
                        } catch (_: Exception) {
                        } finally {
                            runCatching { ssdp?.close() }
                        }
                    }

                    // 3. Tuya / Wipro / Syska / Havells LAN UDP beacon listener (ports 6666 & 6667)
                    for (tuyaPort in listOf(6666, 6667)) {
                        launch {
                            var sock: DatagramSocket? = null
                            try {
                                sock = DatagramSocket(tuyaPort).apply {
                                    reuseAddress = true
                                    broadcast = true
                                    soTimeout = 500
                                }
                                val deadline = System.currentTimeMillis() + 2600L
                                val buf = ByteArray(2048)
                                while (System.currentTimeMillis() < deadline) {
                                    try {
                                        val p = DatagramPacket(buf, buf.size)
                                        sock.receive(p)
                                        val host = p.address.hostAddress ?: continue
                                        if (p.length >= 16) {
                                            val rawText = decodeTuyaUdpText(p.data, p.length)
                                            val hasTuyaMagic = (p.data[0].toInt() == 0x00 && p.data[1].toInt() == 0x00 &&
                                                (p.data[2].toInt() == 0x55 || p.data[2].toInt() == 0x66))
                                            val looksTuyaJson = rawText.contains("gwId") || rawText.contains("productKey")
                                            if (hasTuyaMagic || looksTuyaJson) {
                                                val gwId = Regex("\"gwId\"\\s*:\\s*\"([^\"]+)\"")
                                                    .find(rawText)?.groupValues?.getOrNull(1).orEmpty()
                                                if (gwId.isNotBlank()) {
                                                    prefs.edit().putString("id_$host", gwId).apply()
                                                }
                                                val knownName = if (gwId.isNotBlank()) prefs.getString("name_$gwId", "").orEmpty() else ""
                                                val label = when {
                                                    knownName.isNotBlank() -> "$knownName ($host)"
                                                    gwId.isNotBlank() -> "Wipro / Tuya ($gwId)"
                                                    else -> "Wipro / Syska / Tuya Bulb ($host)"
                                                }
                                                putBulb(
                                                    host,
                                                    DiscoveredSmartBulb(
                                                        host = host,
                                                        name = label,
                                                        protocol = BulbProtocol.TUYA_LAN,
                                                        deviceId = gwId
                                                    )
                                                )
                                            }
                                        }
                                    } catch (_: SocketTimeoutException) {
                                    }
                                }
                            } catch (_: Exception) {
                            } finally {
                                runCatching { sock?.close() }
                            }
                        }
                    }

                    // 3b. Active TCP 6668 (Tuya/Wipro LAN) & 55443 (Yeelight) subnet / ARP probe (works over Phone Hotspot!)
                    launch {
                        val candidates = collectLanCandidateHosts()
                        val sem = Semaphore(48)
                        val jobs = candidates.map { ip ->
                            async {
                                sem.withPermit {
                                    if (probeTcpPort(ip, 6668, 220)) {
                                        var savedId = prefs.getString("id_$ip", "").orEmpty()
                                        if (savedId.isBlank()) {
                                            savedId = resolveTuyaIdOverTcp(ip)
                                        }
                                        val knownName = if (savedId.isNotBlank()) prefs.getString("name_$savedId", "").orEmpty() else ""
                                        val label = if (knownName.isNotBlank()) "$knownName ($ip)" else "Wipro / Tuya Wi-Fi Bulb ($ip)"
                                        putBulb(
                                            ip,
                                            DiscoveredSmartBulb(
                                                host = ip,
                                                name = label,
                                                protocol = BulbProtocol.TUYA_LAN,
                                                deviceId = savedId
                                            )
                                        )
                                    } else if (probeTcpPort(ip, 55443, 180)) {
                                        putBulb(
                                            ip,
                                            DiscoveredSmartBulb(
                                                host = ip,
                                                name = "Yeelight / Mi Bulb ($ip)",
                                                protocol = BulbProtocol.YEELIGHT
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        jobs.awaitAll()
                    }

                    // 4. Bluetooth LE Smart Bulb scanner (Wipro, Syska, WiZ, Yeelight, Tapo, LED lamps)
                    launch {
                        if (!hasBleScanPermission()) return@launch
                        val mgr = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                        val adapter = mgr?.adapter
                        val scanner = if (adapter?.isEnabled == true) adapter.bluetoothLeScanner else null
                        if (scanner == null) return@launch

                        val callback = object : ScanCallback() {
                            override fun onScanResult(callbackType: Int, result: ScanResult) {
                                val dev = result.device ?: return
                                val addr = dev.address ?: return
                                val advName = runCatching { result.scanRecord?.deviceName ?: dev.name }.getOrNull().orEmpty().trim()
                                val hasBulbName = BLE_BULB_KEYWORDS.any { advName.contains(it, ignoreCase = true) }
                                val serviceUuids = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid.toString().lowercase() }
                                val hasLightUuid = serviceUuids.any {
                                    it.startsWith("0000a201") || it.startsWith("0000fd50") || it.startsWith("0000fe95")
                                }
                                if (hasBulbName || hasLightUuid) {
                                    val label = if (advName.isNotBlank()) "$advName (BLE)" else "Smart BLE Bulb ($addr)"
                                    putBulb(
                                        addr,
                                        DiscoveredSmartBulb(
                                            host = addr,
                                            name = label,
                                            protocol = BulbProtocol.BLE_LIGHT,
                                            isBle = true
                                        )
                                    )
                                }
                            }
                        }

                        runCatching {
                            val settings = ScanSettings.Builder()
                                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                                .build()
                            scanner.startScan(null, settings, callback)
                            delay(2600L)
                        }
                        runCatching { scanner.stopScan(callback) }
                    }
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun selectManualBulb(spec: String, brandId: String) {
        val parts = spec.split('|', limit = 3)
        val clean = parts.getOrNull(0)?.trim().orEmpty()
        if (clean.isEmpty()) return
        val devId = parts.getOrNull(1)?.trim().orEmpty()
        val localKey = parts.getOrNull(2)?.trim().orEmpty()
        if (devId.isNotEmpty()) prefs.edit().putString("id_$clean", devId).apply()
        if (localKey.length == 16) {
            prefs.edit().putString("key_$clean", localKey).apply()
            if (devId.isNotEmpty()) {
                val known = prefs.getStringSet("tuya_known_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
                known.add(devId)
                prefs.edit()
                    .putString("key_$devId", localKey)
                    .putStringSet("tuya_known_ids", known)
                    .apply()
            }
        }

        val proto = when (brandId) {
            "bulb_yeelight" -> BulbProtocol.YEELIGHT
            "bulb_wipro", "bulb_syska", "bulb_tuya" -> BulbProtocol.TUYA_LAN
            else -> if (localKey.length == 16 || devId.isNotEmpty()) BulbProtocol.TUYA_LAN else BulbProtocol.PHILIPS_WIZ
        }
        val storedId = devId.ifEmpty { prefs.getString("id_$clean", "").orEmpty().ifBlank { resolveTuyaIdOverTcp(clean) } }
        _connectedBulb.value = DiscoveredSmartBulb(clean, "Smart Bulb ($clean)", proto, deviceId = storedId)
    }

    fun selectBulb(bulb: DiscoveredSmartBulb) {
        val savedId = bulb.deviceId.ifBlank { prefs.getString("id_${bulb.host}", "").orEmpty() }
        if (savedId.isNotBlank()) prefs.edit().putString("id_${bulb.host}", savedId).apply()
        _connectedBulb.value = bulb.copy(deviceId = savedId)
    }

    fun disconnect() {
        sceneLoopJob?.cancel()
        sceneLoopJob = null
        _connectedBulb.value = null
    }

    fun stopSceneLoop() {
        sceneLoopJob?.cancel()
        sceneLoopJob = null
    }

    fun startSceneLoop(
        colors: List<Triple<Int, Int, Int>>,
        stepDelayMs: Long,
        onError: (String) -> Unit = {}
    ) {
        startDynamicScene(
            effect = BulbDynamicEffect.FLASH,
            colors = colors,
            speedPct = (100 - ((stepDelayMs - 400L) / 40L).toInt()).coerceIn(10, 100),
            brightnessPct = lastBrightnessPct,
            isWhiteScene = false,
            tempKelvin = null,
            onError = onError
        )
    }

    fun startDynamicScene(
        effect: BulbDynamicEffect,
        colors: List<Triple<Int, Int, Int>>,
        speedPct: Int = 70,
        brightnessPct: Int = 85,
        isWhiteScene: Boolean = false,
        tempKelvin: Int? = null,
        onError: (String) -> Unit = {}
    ) {
        sceneLoopJob?.cancel()
        val safeBright = brightnessPct.coerceIn(5, 100)
        lastBrightnessPct = safeBright
        if (isWhiteScene && effect == BulbDynamicEffect.STATIC && tempKelvin != null) {
            scope.launch {
                applyStateInternal(power = true, brightness = safeBright, rgb = null, tempKelvin = tempKelvin, onError = onError)
            }
            return
        }
        if (colors.isEmpty()) return
        if (effect == BulbDynamicEffect.STATIC || colors.size == 1 && effect == BulbDynamicEffect.FLASH) {
            scope.launch {
                applyStateInternal(power = true, brightness = safeBright, rgb = colors.first(), tempKelvin = null, onError = onError)
            }
            return
        }
        val speedNorm = speedPct.coerceIn(5, 100)
        val stepDelayMs = (2400L - (speedNorm * 21L)).coerceIn(280L, 2400L)
        sceneLoopJob = scope.launch {
            var idx = 0
            while (isActive && _connectedBulb.value != null) {
                val c1 = colors[idx % colors.size]
                if (effect == BulbDynamicEffect.FLASH) {
                    applyStateInternal(power = true, brightness = safeBright, rgb = c1, tempKelvin = null, onError = onError)
                    idx++
                    delay(stepDelayMs)
                } else {
                    // Breath: smooth ramp down & back up or blend to next color
                    val c2 = colors[(idx + 1) % colors.size]
                    val steps = 8
                    val sliceMs = (stepDelayMs / steps).coerceIn(90L, 450L)
                    for (s in 0 until steps) {
                        if (!isActive || _connectedBulb.value == null) break
                        val f = s / steps.toFloat()
                        val bFactor = if (colors.size == 1) {
                            val wave = kotlin.math.sin(f * Math.PI).toFloat()
                            (12 + ((safeBright - 12) * wave).toInt()).coerceIn(8, 100)
                        } else safeBright
                        val mixRgb = if (colors.size > 1) {
                            Triple(
                                (c1.first + (c2.first - c1.first) * f).toInt(),
                                (c1.second + (c2.second - c1.second) * f).toInt(),
                                (c1.third + (c2.third - c1.third) * f).toInt()
                            )
                        } else c1
                        applyStateInternal(power = true, brightness = bFactor, rgb = mixRgb, tempKelvin = null, onError = onError)
                        delay(sliceMs)
                    }
                    idx++
                }
            }
        }
    }

    fun setSleepTimer(minutes: Int, onFinished: () -> Unit = {}) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _sleepRemainingSeconds.value = 0
            return
        }
        val totalSec = minutes * 60
        _sleepRemainingSeconds.value = totalSec
        sleepTimerJob = scope.launch {
            var rem = totalSec
            while (isActive && rem > 0) {
                delay(1000L)
                rem--
                _sleepRemainingSeconds.value = rem
            }
            if (isActive && rem <= 0) {
                _sleepRemainingSeconds.value = 0
                applyStateInternal(power = false)
                onFinished()
            }
        }
    }

    fun addOrUpdateSchedule(item: BulbScheduleItem) {
        val current = _schedules.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == item.id }
        if (existingIdx >= 0) current[existingIdx] = item else current.add(item)
        _schedules.value = current
        saveSchedulesToPrefs(current)
    }

    fun toggleSchedule(id: String, enabled: Boolean) {
        val updated = _schedules.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _schedules.value = updated
        saveSchedulesToPrefs(updated)
    }

    fun deleteSchedule(id: String) {
        val updated = _schedules.value.filterNot { it.id == id }
        _schedules.value = updated
        saveSchedulesToPrefs(updated)
    }

    private fun startScheduleWatcherLoop() {
        scope.launch {
            while (isActive) {
                runCatching {
                    val cal = Calendar.getInstance()
                    val minuteStamp = SimpleDateFormat("yyyyMMddHHmm", Locale.US).format(cal.time)
                    if (minuteStamp != lastTriggeredScheduleMinute) {
                        val h = cal.get(Calendar.HOUR_OF_DAY)
                        val m = cal.get(Calendar.MINUTE)
                        val dowBit = cal.get(Calendar.DAY_OF_WEEK) - 1 // Calendar.SUNDAY=1 -> bit 0
                        var firedOneShot = false
                        val list = _schedules.value
                        val nextList = list.map { sc ->
                            val dayMatches = sc.daysMask == 0 || sc.daysMask == 127 || ((sc.daysMask and (1 shl dowBit)) != 0)
                            if (sc.enabled && sc.hour24 == h && sc.minute == m && dayMatches) {
                                lastTriggeredScheduleMinute = minuteStamp
                                applyStateInternal(power = sc.turnOn)
                                if (sc.daysMask == 0) {
                                    firedOneShot = true
                                    sc.copy(enabled = false)
                                } else sc
                            } else sc
                        }
                        if (firedOneShot) {
                            _schedules.value = nextList
                            saveSchedulesToPrefs(nextList)
                        }
                    }
                }
                delay(10_000L)
            }
        }
    }

    private fun loadSchedulesFromPrefs(): List<BulbScheduleItem> {
        val raw = prefs.getString("bulb_schedules_json", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                BulbScheduleItem(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    hour24 = o.optInt("hour24", 18),
                    minute = o.optInt("minute", 0),
                    turnOn = o.optBoolean("turnOn", true),
                    daysMask = o.optInt("daysMask", 127),
                    enabled = o.optBoolean("enabled", true)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveSchedulesToPrefs(list: List<BulbScheduleItem>) {
        val arr = JSONArray()
        list.forEach { sc ->
            arr.put(
                JSONObject()
                    .put("id", sc.id)
                    .put("hour24", sc.hour24)
                    .put("minute", sc.minute)
                    .put("turnOn", sc.turnOn)
                    .put("daysMask", sc.daysMask)
                    .put("enabled", sc.enabled)
            )
        }
        prefs.edit().putString("bulb_schedules_json", arr.toString()).apply()
    }

    fun setState(
        power: Boolean? = null,
        brightness: Int? = null,
        rgb: Triple<Int, Int, Int>? = null,
        tempKelvin: Int? = null,
        onError: (String) -> Unit = {}
    ) {
        if (power == false || rgb != null || tempKelvin != null) {
            sceneLoopJob?.cancel()
            sceneLoopJob = null
        }
        scope.launch {
            applyStateInternal(power, brightness, rgb, tempKelvin, onError)
        }
    }

    private suspend fun applyStateInternal(
        power: Boolean? = null,
        brightness: Int? = null,
        rgb: Triple<Int, Int, Int>? = null,
        tempKelvin: Int? = null,
        onError: (String) -> Unit = {}
    ) {
        brightness?.let { lastBrightnessPct = it.coerceIn(1, 100) }
        if (rgb != null) {
            lastColourRgb = rgb
            lastModeIsWhite = false
        } else if (tempKelvin != null) {
            lastModeIsWhite = true
        }
        val target = _connectedBulb.value ?: return
        runCatching {
            when (target.protocol) {
                BulbProtocol.PHILIPS_WIZ -> {
                        val params = JSONObject().apply {
                            power?.let { put("state", it) }
                            brightness?.let { put("dimming", it.coerceIn(10, 100)) }
                            rgb?.let { (r, g, b) ->
                                put("r", r.coerceIn(0, 255))
                                put("g", g.coerceIn(0, 255))
                                put("b", b.coerceIn(0, 255))
                            }
                            tempKelvin?.let { put("temp", it.coerceIn(2200, 6500)) }
                        }
                        val cmd = JSONObject().put("method", "setPilot").put("params", params).toString()
                        val bytes = cmd.toByteArray(Charsets.UTF_8)
                        DatagramSocket().use { sock ->
                            sock.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(target.host), 38899))
                        }
                    }

                    BulbProtocol.YEELIGHT -> {
                        Socket().use { sock ->
                            sock.connect(InetSocketAddress(target.host, 55443), 2500)
                            val out = sock.getOutputStream()
                            val cmds = mutableListOf<String>()
                            power?.let {
                                val st = if (it) "on" else "off"
                                cmds += """{"id":1,"method":"set_power","params":["$st","smooth",300]}"""
                            }
                            brightness?.let {
                                cmds += """{"id":2,"method":"set_bright","params":[${it.coerceIn(1, 100)},"smooth",300]}"""
                            }
                            rgb?.let { (r, g, b) ->
                                val packed = (r shl 16) or (g shl 8) or b
                                cmds += """{"id":3,"method":"set_rgb","params":[$packed,"smooth",300]}"""
                            }
                            tempKelvin?.let {
                                cmds += """{"id":4,"method":"set_ct_abx","params":[${it.coerceIn(1700, 6500)},"smooth",300]}"""
                            }
                            for (c in cmds) {
                                out.write((c + "\r\n").toByteArray(Charsets.UTF_8))
                            }
                            out.flush()
                        }
                    }

                    BulbProtocol.TUYA_LAN -> {
                        var storedId = target.deviceId.ifBlank { prefs.getString("id_${target.host}", "").orEmpty() }
                        if (storedId.isBlank()) {
                            storedId = resolveTuyaIdOverTcp(target.host)
                        }
                        var storedKey = prefs.getString("key_${target.host}", "").orEmpty()
                        if (storedKey.length != 16 && storedId.isNotBlank()) {
                            storedKey = prefs.getString("key_$storedId", "").orEmpty()
                                .ifBlank { cloudSyncPrefs.getString("key_$storedId", "").orEmpty() }
                            if (storedKey.length == 16) {
                                prefs.edit()
                                    .putString("id_${target.host}", storedId)
                                    .putString("key_${target.host}", storedKey)
                                    .apply()
                            }
                        }
                        if (storedId.isBlank() || storedKey.length != 16) {
                            val idNote = if (storedId.isNotBlank()) " (ID: $storedId)" else ""
                            onError(
                                "Tuya/Wipro bulb detected at ${target.host}$idNote. Use Settings -> Tuya Cloud Auto-Sync or Connect -> Wi-Fi Bulb -> Advanced to link LocalKey."
                            )
                            return@runCatching
                        }
                        val dps = JSONObject().apply {
                            power?.let { put("20", it) }
                            when {
                                rgb != null -> {
                                    put("21", "colour")
                                    put("24", rgbToTuyaHsvHex(rgb.first, rgb.second, rgb.third, brightness ?: lastBrightnessPct))
                                }
                                tempKelvin != null -> {
                                    put("21", "white")
                                    brightness?.let { put("22", (it.coerceIn(1, 100) * 10).coerceIn(10, 1000)) }
                                    put("23", ((tempKelvin.coerceIn(2700, 6500) - 2700) * 1000 / 3800).coerceIn(0, 1000))
                                }
                                brightness != null -> {
                                    val savedRgb = lastColourRgb
                                    if (!lastModeIsWhite && savedRgb != null) {
                                        put("21", "colour")
                                        put("24", rgbToTuyaHsvHex(savedRgb.first, savedRgb.second, savedRgb.third, brightness))
                                    } else {
                                        put("21", "white")
                                        put("22", (brightness.coerceIn(1, 100) * 10).coerceIn(10, 1000))
                                    }
                                }
                            }
                        }
                        if (dps.length() > 0) {
                            val tSeconds = System.currentTimeMillis() / 1000L
                            val payload = JSONObject()
                                .put("devId", storedId)
                                .put("uid", storedId)
                                .put("t", tSeconds.toString())
                                .put("dps", dps)
                                .toString()
                            val packet = buildTuya33Packet(seqCounter.getAndIncrement(), payload, storedKey)
                            Socket().use { sock ->
                                sock.connect(InetSocketAddress(target.host, 6668), 2500)
                                sock.soTimeout = 2500
                                sock.getOutputStream().use { out ->
                                    out.write(packet)
                                    out.flush()
                                }
                            }
                        }
                    }

                    BulbProtocol.BLE_LIGHT -> {
                        onError("BLE light '${target.name}' found. Use Wi-Fi (Wipro/Tuya LocalKey, WiZ, Yeelight) or IR LED for full control.")
                    }
                }
            }.onFailure { err ->
                onError("Bulb command failed: ${err.message ?: "check connection"}")
            }
    }

    private fun hasBleScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    android.Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun probeTcpPort(host: String, port: Int, timeoutMs: Int): Boolean {
        return runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    private fun collectLanCandidateHosts(): List<String> {
        val hosts = linkedSetOf<String>()
        val localIps = linkedSetOf<String>()
        // 1. Read ARP / neighbor table first (finds devices connected to Phone Hotspot immediately)
        runCatching {
            File("/proc/net/arp").takeIf { it.canRead() }?.useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    val ip = cols.firstOrNull().orEmpty()
                    val flags = cols.getOrNull(2).orEmpty()
                    if (ip.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}")) && flags != "0x0" && !ip.startsWith("127.")) {
                        hosts += ip
                    }
                }
            }
        }
        // 2. Active Wi-Fi / Hotspot /24 subnet sweep
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    val inet = addr.address as? Inet4Address ?: continue
                    val ip = inet.hostAddress ?: continue
                    if (ip.startsWith("127.")) continue
                    localIps += ip
                    val parts = ip.split('.')
                    if (parts.size == 4) {
                        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
                        for (oct in 1..254) {
                            val cand = "$prefix.$oct"
                            if (cand != ip) hosts += cand
                        }
                    }
                }
            }
        }
        hosts.removeAll(localIps)
        return hosts.toList()
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val list = linkedSetOf<InetAddress>()
        runCatching { list += InetAddress.getByName("255.255.255.255") }
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    val inet = addr.address as? Inet4Address ?: continue
                    val host = inet.hostAddress ?: continue
                    if (host.startsWith("127.")) continue
                    addr.broadcast?.let { list += it }
                    val parts = host.split('.')
                    if (parts.size == 4) {
                        runCatching {
                            list += InetAddress.getByName("${parts[0]}.${parts[1]}.${parts[2]}.255")
                        }
                    }
                }
            }
        }
        return list.toList()
    }

    private fun resolveTuyaIdOverTcp(host: String): String {
        val knownIds = buildSet {
            addAll(prefs.getStringSet("tuya_known_ids", emptySet()).orEmpty())
            cloudSyncPrefs.all.keys.filter { it.startsWith("key_") && !it.contains('.') }
                .forEach { add(it.removePrefix("key_")) }
        }.filter { id ->
            prefs.getString("key_$id", "").orEmpty().length == 16 ||
                cloudSyncPrefs.getString("key_$id", "").orEmpty().length == 16
        }
        if (knownIds.isEmpty()) return ""
        if (knownIds.size == 1) {
            val onlyId = knownIds.first()
            prefs.edit().putString("id_$host", onlyId).apply()
            return onlyId
        }
        // Multiple synced Tuya bulbs: probe TCP 6668 with DP_QUERY to match whichever key succeeds
        for (candidateId in knownIds) {
            val key = prefs.getString("key_$candidateId", "").orEmpty()
                .ifBlank { cloudSyncPrefs.getString("key_$candidateId", "").orEmpty() }
            if (key.length != 16) continue
            val ok = runCatching {
                val qPayload = JSONObject()
                    .put("gwId", candidateId)
                    .put("devId", candidateId)
                    .put("uid", candidateId)
                    .put("t", (System.currentTimeMillis() / 1000L).toString())
                    .toString()
                val pkt = buildTuya33Packet(seqCounter.getAndIncrement(), qPayload, key, cmd = 0x0A, withHeader33 = false)
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, 6668), 600)
                    s.soTimeout = 700
                    s.getOutputStream().write(pkt)
                    s.getOutputStream().flush()
                    val buf = ByteArray(1024)
                    val read = s.getInputStream().read(buf)
                    read >= 24 && buf[11].toInt() == 0
                }
            }.getOrDefault(false)
            if (ok) {
                prefs.edit()
                    .putString("id_$host", candidateId)
                    .putString("key_$host", key)
                    .apply()
                return candidateId
            }
        }
        val fallback = knownIds.first()
        prefs.edit().putString("id_$host", fallback).apply()
        return fallback
    }

    private fun decodeTuyaUdpText(data: ByteArray, length: Int): String {
        val raw = String(data, 0, length, Charsets.UTF_8)
        if (raw.contains("gwId") || raw.contains("productKey")) return raw
        if (length <= 28) return raw
        return runCatching {
            val encLen = ByteBuffer.wrap(data, 12, 4).int - 8
            val start = 20
            val len = if (encLen > 0 && start + encLen <= length) encLen else (length - start - 8)
            if (len <= 0) return raw
            val encBytes = data.copyOfRange(start, start + len)
            val md5Key = MessageDigest.getInstance("MD5").digest("yGAdlopoPVldABfn".toByteArray(Charsets.UTF_8))
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(md5Key, "AES"))
            String(cipher.doFinal(encBytes), Charsets.UTF_8)
        }.getOrDefault(raw)
    }

    companion object {
        private val BLE_BULB_KEYWORDS = listOf(
            "wipro", "syska", "wiz", "yeelight", "tapo", "philips",
            "halonix", "bajaj", "havells", "tuya", "bulb", "lamp", "light", "mesh"
        )

        internal fun rgbToTuyaHsvHex(r: Int, g: Int, b: Int, vPctOverride: Int? = null): String {
            val hsv = FloatArray(3)
            android.graphics.Color.RGBToHSV(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255), hsv)
            val h = hsv[0].toInt().coerceIn(0, 360)
            val s = (hsv[1] * 1000f).toInt().coerceIn(0, 1000)
            val v = if (vPctOverride != null) {
                (vPctOverride.coerceIn(1, 100) * 10).coerceIn(10, 1000)
            } else {
                (hsv[2] * 1000f).toInt().coerceIn(10, 1000)
            }
            return String.format(Locale.US, "%04x%04x%04x", h, s, v)
        }

        internal fun buildTuya33Packet(
            seq: Int,
            payloadJson: String,
            localKey: String,
            cmd: Int = 0x00000007,
            withHeader33: Boolean = true
        ): ByteArray {
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            val keySpec = SecretKeySpec(localKey.toByteArray(Charsets.UTF_8), "AES")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec)
            val encrypted = cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8))

            val body = if (withHeader33) {
                val header33 = ByteArray(15)
                header33[0] = '3'.code.toByte()
                header33[1] = '.'.code.toByte()
                header33[2] = '3'.code.toByte()
                header33 + encrypted
            } else {
                encrypted
            }
            val lenField = body.size + 8

            val header = ByteBuffer.allocate(16).apply {
                putInt(0x000055AA)
                putInt(seq)
                putInt(cmd)
                putInt(lenField)
            }.array()

            val frameWithoutCrc = header + body
            val crc = CRC32().apply { update(frameWithoutCrc) }.value.toInt()
            return ByteBuffer.allocate(frameWithoutCrc.size + 8).apply {
                put(frameWithoutCrc)
                putInt(crc)
                putInt(0x0000AA55)
            }.array()
        }
    }
}
