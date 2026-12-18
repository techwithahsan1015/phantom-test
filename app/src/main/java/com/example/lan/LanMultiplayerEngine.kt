package com.example.lan

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.example.data.GameMode
import com.example.data.RoomPlayer
import com.example.game.ArBattleEngine
import com.example.game.VirtualTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

private const val LAN_TAG = "LanMultiplayer"
const val LAN_TCP_PORT = 45678
const val LAN_UDP_DISCOVERY_PORT = 45679

data class DiscoveredLanRoom(
    val roomCode: String,
    val hostIp: String,
    val hostCallsign: String,
    val modeId: String,
    val playerCount: Int,
    val maxPlayers: Int,
    val status: String,
    val lastSeenMs: Long
) {
    val mode: GameMode get() = GameMode.fromId(modeId)
}

data class LanPlayerState(
    val playerId: String,
    val callsign: String,
    val isHost: Boolean,
    val ready: Boolean,
    val connected: Boolean,
    val hp: Int = VirtualTarget.MAX_HP,
    val shield: Int = VirtualTarget.MAX_SHIELD,
    val eliminations: Int = 0,
    val deaths: Int = 0,
    val score: Int = 0,
    val posX: Float = 0.5f,
    val posY: Float = 0.42f
) {
    fun toRoomPlayer(roomCode: String, allIds: List<String>): RoomPlayer = RoomPlayer(
        id = playerId,
        userId = playerId,
        roomCode = roomCode,
        memberUids = allIds,
        callsign = callsign,
        avatarKey = "phantom",
        ready = ready,
        connected = connected,
        hp = hp.toLong(),
        shield = shield.toLong(),
        score = score.toLong(),
        eliminations = eliminations.toLong(),
        posX = posX.toDouble(),
        posY = posY.toDouble()
    )
}

data class LanRoomSnapshot(
    val roomCode: String,
    val hostIp: String,
    val mode: GameMode,
    val maxPlayers: Int,
    val status: String, // WAITING, PLAYING, FINISHED
    val winnerId: String = "",
    val winnerCallsign: String = "",
    val matchSeq: Int = 0,
    val players: List<LanPlayerState> = emptyList(),
    val lastEventText: String = ""
)

data class LanDamageNotice(
    val seq: Long,
    val fromCallsign: String,
    val eliminated: Boolean,
    val damage: Int = VirtualTarget.DAMAGE_PER_HIT,
    val isHeadshot: Boolean = false
)

object LanNetworkUtils {
    /**
     * Detects the best local IPv4 address for Wi-Fi or Mobile Hotspot LAN play.
     * Prioritizes Android hotspot (ap/swlan) and Wi-Fi (wlan) interfaces.
     */
    fun getLocalIpv4Address(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                val priority = when {
                    name.contains("ap") || name.contains("swlan") -> 0
                    name.contains("wlan") -> 1
                    name.contains("rndis") || name.contains("eth") -> 2
                    else -> 3
                }
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        addr.hostAddress?.let { ip -> candidates.add(priority to ip) }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun getBroadcastAddresses(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        try {
            result.add(InetAddress.getByName("255.255.255.255"))
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (ia in iface.interfaceAddresses) {
                    ia.broadcast?.let { result.add(it) }
                }
            }
        } catch (_: Exception) {
            // Keep default broadcast
        }
        return result.toList()
    }

    fun parseInvite(rawCode: String, rawIp: String): Pair<String, String> {
        val trimmedCode = rawCode.trim()
        val trimmedIp = rawIp.trim()
        if (trimmedCode.contains("@")) {
            val parts = trimmedCode.split("@", limit = 2)
            val code = parts[0].uppercase().filter { it.isLetterOrDigit() }
            val ip = parts[1].trim().ifBlank { trimmedIp }
            return code to ip
        }
        if (trimmedIp.contains("@")) {
            val parts = trimmedIp.split("@", limit = 2)
            val code = parts[0].uppercase().filter { it.isLetterOrDigit() }
            val ip = parts[1].trim()
            return code to ip
        }
        return trimmedCode.uppercase().filter { it.isLetterOrDigit() } to trimmedIp
    }

    fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    fun sanitizeCallsign(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\- ]"), "").take(18)
        return if (cleaned.length < 2) "Operator" else cleaned
    }
}

/**
 * Real offline Wi-Fi / Mobile Hotspot LAN multiplayer engine (Mini Militia style).
 * Uses TCP sockets (port 45678) for reliable room/lobby/combat sync with host-authoritative
 * 20-damage validation, and UDP broadcast beacons (port 45679) for zero-typing room discovery.
 */
class LanMultiplayerEngine(private val context: Context) {

    val localPlayerId: String = "lan_" + UUID.randomUUID().toString().replace("-", "").take(10)

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isHost = MutableStateFlow(false)
    val isHost: StateFlow<Boolean> = _isHost.asStateFlow()

    private val _roomState = MutableStateFlow<LanRoomSnapshot?>(null)
    val roomState: StateFlow<LanRoomSnapshot?> = _roomState.asStateFlow()

    private val _discoveredRooms = MutableStateFlow<List<DiscoveredLanRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredLanRoom>> = _discoveredRooms.asStateFlow()

    private val _statusError = MutableStateFlow<String?>(null)
    val statusError: StateFlow<String?> = _statusError.asStateFlow()

    private val _connecting = MutableStateFlow(false)
    val connecting: StateFlow<Boolean> = _connecting.asStateFlow()

    private val _damageNotice = MutableStateFlow<LanDamageNotice?>(null)
    val damageNotice: StateFlow<LanDamageNotice?> = _damageNotice.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var beaconSocket: DatagramSocket? = null
    private var discoverySocket: DatagramSocket? = null
    private var clientSocket: Socket? = null
    private var clientWriter: BufferedWriter? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private var acceptJob: Job? = null
    private var beaconJob: Job? = null
    private var discoveryJob: Job? = null
    private var clientReadJob: Job? = null
    private var hostTickJob: Job? = null

    private val clientWriters = ConcurrentHashMap<String, BufferedWriter>()
    private val hostPlayers = ConcurrentHashMap<String, LanPlayerState>()
    private val stateLock = Any()
    private var damageSeq = 0L

    private fun ensureScope(): CoroutineScope {
        if (!scope.isActive) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        }
        return scope
    }

    fun clearError() {
        _statusError.value = null
    }

    fun clearDamageNotice() {
        _damageNotice.value = null
    }

    // --- HOST FLOW ---

    fun hostRoom(callsign: String, mode: GameMode, maxPlayers: Int) {
        stopAll()
        val s = ensureScope()
        val cleanName = LanNetworkUtils.sanitizeCallsign(callsign)
        val clampedMax = maxPlayers.coerceIn(2, 4)
        val roomCode = LanNetworkUtils.generateRoomCode()
        val hostIp = LanNetworkUtils.getLocalIpv4Address().ifBlank { "192.168.43.1" }

        _isHost.value = true
        _statusError.value = null
        hostPlayers.clear()
        clientWriters.clear()

        val hostPlayer = LanPlayerState(
            playerId = localPlayerId,
            callsign = cleanName,
            isHost = true,
            ready = true,
            connected = true,
            posX = 0.28f,
            posY = 0.42f
        )
        hostPlayers[localPlayerId] = hostPlayer
        _roomState.value = LanRoomSnapshot(
            roomCode = roomCode,
            hostIp = hostIp,
            mode = mode,
            maxPlayers = clampedMax,
            status = "WAITING",
            players = listOf(hostPlayer),
            lastEventText = "Room $roomCode opened on $hostIp"
        )

        acceptJob = s.launch {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(LAN_TCP_PORT))
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val socket = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    s.launch { handleClientConnection(socket, roomCode) }
                }
            } catch (e: Exception) {
                Log.e(LAN_TAG, "Host server error", e)
                _statusError.value = "Could not start local server on port $LAN_TCP_PORT: ${e.message}"
            }
        }

        beaconJob = s.launch {
            try {
                val ds = DatagramSocket()
                ds.broadcast = true
                beaconSocket = ds
                while (isActive) {
                    val snap = _roomState.value ?: break
                    val liveIp = LanNetworkUtils.getLocalIpv4Address().ifBlank { snap.hostIp }
                    if (liveIp != snap.hostIp) {
                        _roomState.value = snap.copy(hostIp = liveIp)
                    }
                    val beacon = JSONObject()
                        .put("type", "BEACON")
                        .put("roomCode", snap.roomCode)
                        .put("hostIp", liveIp)
                        .put("hostCallsign", cleanName)
                        .put("modeId", snap.mode.id)
                        .put("playerCount", hostPlayers.values.count { it.connected })
                        .put("maxPlayers", snap.maxPlayers)
                        .put("status", snap.status)
                        .toString()
                        .toByteArray(Charsets.UTF_8)
                    for (bAddr in LanNetworkUtils.getBroadcastAddresses()) {
                        try {
                            ds.send(DatagramPacket(beacon, beacon.size, bAddr, LAN_UDP_DISCOVERY_PORT))
                        } catch (_: Exception) {
                            // Ignore per-interface broadcast failures
                        }
                    }
                    delay(1000L)
                }
            } catch (e: Exception) {
                Log.w(LAN_TAG, "UDP beacon unavailable: ${e.message}")
            }
        }

        hostTickJob = s.launch {
            while (isActive) {
                delay(250L)
                val snap = _roomState.value
                if (snap != null && snap.status == "PLAYING") {
                    broadcastHostState()
                }
            }
        }
    }

    private suspend fun handleClientConnection(socket: Socket, expectedCode: String) =
        withContext(Dispatchers.IO) {
            var boundPlayerId: String? = null
            try {
                socket.tcpNoDelay = true
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

                val firstLine = reader.readLine() ?: return@withContext
                val joinMsg = JSONObject(firstLine)
                if (joinMsg.optString("type") != "JOIN") return@withContext

                val reqCode = joinMsg.optString("roomCode").uppercase()
                val pid = joinMsg.optString("playerId")
                val callsign = LanNetworkUtils.sanitizeCallsign(joinMsg.optString("callsign"))
                val snap = _roomState.value

                if (snap == null || reqCode != expectedCode) {
                    sendLine(writer, JSONObject().put("type", "JOIN_ERR").put("message", "Wrong Room Code ($expectedCode).").toString())
                    return@withContext
                }
                if (snap.status != "WAITING" && !hostPlayers.containsKey(pid)) {
                    sendLine(writer, JSONObject().put("type", "JOIN_ERR").put("message", "Match already started.").toString())
                    return@withContext
                }
                val connectedCount = hostPlayers.values.count { it.connected }
                if (!hostPlayers.containsKey(pid) && connectedCount >= snap.maxPlayers) {
                    sendLine(writer, JSONObject().put("type", "JOIN_ERR").put("message", "Room $expectedCode is full.").toString())
                    return@withContext
                }

                boundPlayerId = pid
                val slotIndex = hostPlayers.size
                val spawnX = (0.28f + (slotIndex % 3) * 0.24f).coerceIn(0.18f, 0.82f)
                val spawnY = (0.34f + (slotIndex % 2) * 0.14f).coerceIn(0.26f, 0.56f)
                val existing = hostPlayers[pid]
                val joined = existing?.copy(callsign = callsign, connected = true)
                    ?: LanPlayerState(
                        playerId = pid,
                        callsign = callsign,
                        isHost = false,
                        ready = false,
                        connected = true,
                        posX = spawnX,
                        posY = spawnY
                    )
                hostPlayers[pid] = joined
                clientWriters[pid] = writer

                sendLine(writer, JSONObject().put("type", "JOIN_OK").put("roomCode", expectedCode).toString())
                updateHostSnapshot(event = "$callsign joined the room")

                while (true) {
                    val line = reader.readLine() ?: break
                    val msg = JSONObject(line)
                    when (msg.optString("type")) {
                        "READY" -> {
                            val ready = msg.optBoolean("ready", false)
                            hostPlayers[pid]?.let { p ->
                                hostPlayers[pid] = p.copy(ready = ready, connected = true)
                                updateHostSnapshot(event = "${p.callsign} is ${if (ready) "READY" else "NOT READY"}")
                            }
                        }
                        "HIT" -> {
                            val targetId = msg.optString("targetId")
                            val isHeadshot = msg.optBoolean("headshot", false)
                            applyAuthoritativeHit(shooterId = pid, targetId = targetId, isHeadshot = isHeadshot)
                        }
                        "LEAVE" -> break
                    }
                }
            } catch (e: Exception) {
                Log.w(LAN_TAG, "Client disconnected: ${e.message}")
            } finally {
                boundPlayerId?.let { pid ->
                    clientWriters.remove(pid)
                    val p = hostPlayers[pid]
                    if (p != null) {
                        if (_roomState.value?.status == "WAITING") {
                            hostPlayers.remove(pid)
                        } else {
                            hostPlayers[pid] = p.copy(connected = false)
                        }
                        updateHostSnapshot(event = "${p.callsign} disconnected")
                    }
                }
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }

    private fun applyAuthoritativeHit(shooterId: String, targetId: String, isHeadshot: Boolean = false) {
        synchronized(stateLock) {
            val snap = _roomState.value ?: return
            if (snap.status != "PLAYING") return
            if (shooterId == targetId) return
            val shooter = hostPlayers[shooterId] ?: return
            val target = hostPlayers[targetId] ?: return
            if (target.hp <= 0) return

            val damage = if (isHeadshot) VirtualTarget.HEADSHOT_DAMAGE_PER_HIT else VirtualTarget.DAMAGE_PER_HIT
            val (newHp, newShield) = ArBattleEngine.applyDamage(
                hp = target.hp,
                shield = target.shield,
                damage = damage
            )
            val eliminated = newHp <= 0
            hostPlayers[targetId] = target.copy(
                hp = newHp,
                shield = newShield,
                deaths = target.deaths + if (eliminated) 1 else 0
            )
            hostPlayers[shooterId] = shooter.copy(
                score = shooter.score + if (eliminated) 120 else damage,
                eliminations = shooter.eliminations + if (eliminated) 1 else 0
            )

            // Notify target (either host locally or client via TCP)
            val noticeText = when {
                eliminated && isHeadshot -> "HEADSHOT! ${shooter.callsign} eliminated ${target.callsign}!"
                eliminated -> "${shooter.callsign} eliminated ${target.callsign}!"
                isHeadshot -> "HEADSHOT! ${shooter.callsign} hit ${target.callsign} (-$damage)"
                else -> "${shooter.callsign} hit ${target.callsign} (-$damage)"
            }
            if (targetId == localPlayerId) {
                _damageNotice.value = LanDamageNotice(++damageSeq, shooter.callsign, eliminated, damage, isHeadshot)
            } else {
                val targetWriter = clientWriters[targetId]
                if (targetWriter != null) {
                    val dmgMsg = JSONObject()
                        .put("type", "DAMAGE")
                        .put("fromCallsign", shooter.callsign)
                        .put("eliminated", eliminated)
                        .put("damage", damage)
                        .put("headshot", isHeadshot)
                        .toString()
                    ensureScope().launch { sendLine(targetWriter, dmgMsg) }
                }
            }

            // Check victory condition (last player standing if 2+ players)
            val activePlayers = hostPlayers.values.filter { it.connected }
            val alivePlayers = activePlayers.filter { it.hp > 0 }
            if (activePlayers.size >= 2 && alivePlayers.size <= 1) {
                val winner = alivePlayers.firstOrNull() ?: shooter
                _roomState.value = snap.copy(
                    status = "FINISHED",
                    winnerId = winner.playerId,
                    winnerCallsign = winner.callsign,
                    players = sortedPlayers(),
                    lastEventText = "${winner.callsign} WINS THE MATCH!"
                )
            } else {
                _roomState.value = snap.copy(
                    players = sortedPlayers(),
                    lastEventText = noticeText
                )
            }
            broadcastHostState()
        }
    }

    fun startMatch() {
        if (!_isHost.value) return
        synchronized(stateLock) {
            val snap = _roomState.value ?: return
            hostPlayers.keys.toList().forEachIndexed { idx, pid ->
                hostPlayers[pid]?.let { p ->
                    hostPlayers[pid] = p.copy(
                        hp = VirtualTarget.MAX_HP,
                        shield = VirtualTarget.MAX_SHIELD,
                        eliminations = 0,
                        deaths = 0,
                        score = 0,
                        posX = (0.24f + (idx % 3) * 0.26f).coerceIn(0.18f, 0.82f),
                        posY = (0.34f + (idx % 2) * 0.14f).coerceIn(0.26f, 0.56f)
                    )
                }
            }
            _roomState.value = snap.copy(
                status = "PLAYING",
                winnerId = "",
                winnerCallsign = "",
                matchSeq = snap.matchSeq + 1,
                players = sortedPlayers(),
                lastEventText = "Match deployed!"
            )
            broadcastHostState()
        }
    }

    fun rematchToLobby() {
        if (!_isHost.value) return
        synchronized(stateLock) {
            val snap = _roomState.value ?: return
            hostPlayers.keys.toList().forEach { pid ->
                hostPlayers[pid]?.let { p ->
                    hostPlayers[pid] = p.copy(
                        ready = p.isHost,
                        hp = VirtualTarget.MAX_HP,
                        shield = VirtualTarget.MAX_SHIELD,
                        eliminations = 0,
                        deaths = 0,
                        score = 0
                    )
                }
            }
            _roomState.value = snap.copy(
                status = "WAITING",
                winnerId = "",
                winnerCallsign = "",
                players = sortedPlayers(),
                lastEventText = "Returned to lobby"
            )
            broadcastHostState()
        }
    }

    fun endMatchEarly() {
        if (!_isHost.value) return
        synchronized(stateLock) {
            val snap = _roomState.value ?: return
            val top = hostPlayers.values.maxByOrNull { it.score }
            _roomState.value = snap.copy(
                status = "FINISHED",
                winnerId = top?.playerId ?: "",
                winnerCallsign = top?.callsign ?: "Draw",
                players = sortedPlayers(),
                lastEventText = "Match ended by host"
            )
            broadcastHostState()
        }
    }

    private fun updateHostSnapshot(event: String) {
        synchronized(stateLock) {
            val snap = _roomState.value ?: return
            _roomState.value = snap.copy(
                players = sortedPlayers(),
                lastEventText = event
            )
            broadcastHostState()
        }
    }

    private fun sortedPlayers(): List<LanPlayerState> =
        hostPlayers.values.sortedWith(compareByDescending<LanPlayerState> { it.isHost }.thenBy { it.callsign })

    private fun broadcastHostState() {
        val snap = _roomState.value ?: return
        val json = serializeState(snap)
        ensureScope().launch {
            clientWriters.entries.toList().forEach { (pid, writer) ->
                if (!sendLine(writer, json)) {
                    clientWriters.remove(pid)
                }
            }
        }
    }

    private fun serializeState(snap: LanRoomSnapshot): String {
        val playersArr = JSONArray()
        snap.players.forEach { p ->
            playersArr.put(
                JSONObject()
                    .put("playerId", p.playerId)
                    .put("callsign", p.callsign)
                    .put("isHost", p.isHost)
                    .put("ready", p.ready)
                    .put("connected", p.connected)
                    .put("hp", p.hp)
                    .put("shield", p.shield)
                    .put("eliminations", p.eliminations)
                    .put("deaths", p.deaths)
                    .put("score", p.score)
                    .put("posX", p.posX.toDouble())
                    .put("posY", p.posY.toDouble())
            )
        }
        return JSONObject()
            .put("type", "STATE")
            .put("roomCode", snap.roomCode)
            .put("hostIp", snap.hostIp)
            .put("modeId", snap.mode.id)
            .put("maxPlayers", snap.maxPlayers)
            .put("status", snap.status)
            .put("winnerId", snap.winnerId)
            .put("winnerCallsign", snap.winnerCallsign)
            .put("matchSeq", snap.matchSeq)
            .put("lastEventText", snap.lastEventText)
            .put("players", playersArr)
            .toString()
    }

    // --- CLIENT DISCOVERY & JOIN ---

    fun startDiscovery() {
        stopDiscovery()
        val s = ensureScope()
        _discoveredRooms.value = emptyList()
        discoveryJob = s.launch {
            try {
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wifi?.createMulticastLock("phantom_strike_lan")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            } catch (_: Exception) {
                // Optional on hotspot devices
            }

            try {
                val ds = DatagramSocket(null)
                ds.reuseAddress = true
                ds.soTimeout = 1200
                ds.bind(InetSocketAddress(LAN_UDP_DISCOVERY_PORT))
                discoverySocket = ds

                val buf = ByteArray(1024)
                val map = mutableMapOf<String, DiscoveredLanRoom>()
                while (isActive && !ds.isClosed) {
                    val now = System.currentTimeMillis()
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        ds.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val json = JSONObject(text)
                        if (json.optString("type") == "BEACON") {
                            val code = json.optString("roomCode")
                            val ip = json.optString("hostIp").ifBlank { packet.address?.hostAddress.orEmpty() }
                            if (code.isNotBlank() && ip.isNotBlank()) {
                                map[code] = DiscoveredLanRoom(
                                    roomCode = code,
                                    hostIp = ip,
                                    hostCallsign = json.optString("hostCallsign", "Host"),
                                    modeId = json.optString("modeId", GameMode.PRIVATE_ROOM.id),
                                    playerCount = json.optInt("playerCount", 1),
                                    maxPlayers = json.optInt("maxPlayers", 4),
                                    status = json.optString("status", "WAITING"),
                                    lastSeenMs = now
                                )
                            }
                        }
                    } catch (_: Exception) {
                        // Timeout used to prune stale beacons cleanly
                    }
                    map.entries.removeAll { now - it.value.lastSeenMs > 4500L }
                    _discoveredRooms.value = map.values.sortedBy { it.roomCode }
                }
            } catch (e: Exception) {
                Log.w(LAN_TAG, "Discovery listener stopped: ${e.message}")
            }
        }
    }

    fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
        try {
            discoverySocket?.close()
        } catch (_: Exception) {
        }
        discoverySocket = null
        try {
            multicastLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        multicastLock = null
    }

    fun joinRoom(
        callsign: String,
        rawRoomCode: String,
        rawHostIp: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val (code, ip) = LanNetworkUtils.parseInvite(rawRoomCode, rawHostIp)
        if (code.length < 4) {
            onError("Enter a valid Room Code (e.g. K7M9P2).")
            return
        }
        if (ip.isBlank()) {
            onError("Enter the Host IP shown on the host phone (or tap a discovered room).")
            return
        }

        stopAll()
        val s = ensureScope()
        _isHost.value = false
        _connecting.value = true
        _statusError.value = null
        val cleanName = LanNetworkUtils.sanitizeCallsign(callsign)

        clientReadJob = s.launch {
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(ip, LAN_TCP_PORT), 4500)
                clientSocket = socket

                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                clientWriter = writer

                val joinPayload = JSONObject()
                    .put("type", "JOIN")
                    .put("roomCode", code)
                    .put("playerId", localPlayerId)
                    .put("callsign", cleanName)
                    .toString()
                if (!sendLine(writer, joinPayload)) {
                    throw IllegalStateException("Failed to send join request.")
                }

                val respLine = reader.readLine() ?: throw IllegalStateException("Host closed the connection.")
                val resp = JSONObject(respLine)
                if (resp.optString("type") != "JOIN_OK") {
                    val err = resp.optString("message", "Could not join room $code.")
                    throw IllegalStateException(err)
                }

                withContext(Dispatchers.Main) {
                    _connecting.value = false
                    onSuccess()
                }

                while (isActive) {
                    val line = reader.readLine() ?: break
                    val msg = JSONObject(line)
                    when (msg.optString("type")) {
                        "STATE" -> {
                            _roomState.value = parseState(msg)
                        }
                        "DAMAGE" -> {
                            _damageNotice.value = LanDamageNotice(
                                seq = ++damageSeq,
                                fromCallsign = msg.optString("fromCallsign", "Opponent"),
                                eliminated = msg.optBoolean("eliminated", false),
                                damage = msg.optInt("damage", VirtualTarget.DAMAGE_PER_HIT),
                                isHeadshot = msg.optBoolean("headshot", false)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                val message = e.localizedMessage ?: "Unable to connect to $ip:$LAN_TCP_PORT"
                _statusError.value = message
                withContext(Dispatchers.Main) {
                    _connecting.value = false
                    onError(message)
                }
            } finally {
                if (_roomState.value != null && !_isHost.value) {
                    _statusError.value = "Disconnected from host."
                }
                closeClientSocket()
            }
        }
    }

    private fun parseState(json: JSONObject): LanRoomSnapshot {
        val arr = json.optJSONArray("players") ?: JSONArray()
        val list = mutableListOf<LanPlayerState>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                LanPlayerState(
                    playerId = o.optString("playerId"),
                    callsign = o.optString("callsign", "Operator"),
                    isHost = o.optBoolean("isHost", false),
                    ready = o.optBoolean("ready", false),
                    connected = o.optBoolean("connected", true),
                    hp = o.optInt("hp", VirtualTarget.MAX_HP),
                    shield = o.optInt("shield", VirtualTarget.MAX_SHIELD),
                    eliminations = o.optInt("eliminations", 0),
                    deaths = o.optInt("deaths", 0),
                    score = o.optInt("score", 0),
                    posX = o.optDouble("posX", 0.5).toFloat(),
                    posY = o.optDouble("posY", 0.42).toFloat()
                )
            )
        }
        return LanRoomSnapshot(
            roomCode = json.optString("roomCode"),
            hostIp = json.optString("hostIp"),
            mode = GameMode.fromId(json.optString("modeId")),
            maxPlayers = json.optInt("maxPlayers", 4),
            status = json.optString("status", "WAITING"),
            winnerId = json.optString("winnerId"),
            winnerCallsign = json.optString("winnerCallsign"),
            matchSeq = json.optInt("matchSeq", 0),
            players = list,
            lastEventText = json.optString("lastEventText")
        )
    }

    // --- SHARED ACTIONS ---

    fun toggleReady() {
        val snap = _roomState.value ?: return
        val me = snap.players.firstOrNull { it.playerId == localPlayerId } ?: return
        val newReady = !me.ready
        if (_isHost.value) {
            hostPlayers[localPlayerId]?.let { p ->
                hostPlayers[localPlayerId] = p.copy(ready = newReady)
                updateHostSnapshot(event = "${p.callsign} is ${if (newReady) "READY" else "NOT READY"}")
            }
        } else {
            val w = clientWriter ?: return
            val payload = JSONObject().put("type", "READY").put("ready", newReady).toString()
            ensureScope().launch { sendLine(w, payload) }
        }
    }

    fun reportHit(targetId: String, isHeadshot: Boolean = false) {
        if (_isHost.value) {
            applyAuthoritativeHit(shooterId = localPlayerId, targetId = targetId, isHeadshot = isHeadshot)
        } else {
            val w = clientWriter ?: return
            val payload = JSONObject()
                .put("type", "HIT")
                .put("targetId", targetId)
                .put("headshot", isHeadshot)
                .toString()
            ensureScope().launch { sendLine(w, payload) }
        }
    }

    private fun sendLine(writer: BufferedWriter, line: String): Boolean {
        return try {
            synchronized(writer) {
                writer.write(line)
                writer.newLine()
                writer.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun closeClientSocket() {
        try {
            clientSocket?.close()
        } catch (_: Exception) {
        }
        clientSocket = null
        clientWriter = null
    }

    fun leaveRoom() {
        if (!_isHost.value) {
            val w = clientWriter
            if (w != null) {
                ensureScope().launch {
                    sendLine(w, JSONObject().put("type", "LEAVE").toString())
                    closeClientSocket()
                }
            }
        }
        stopAll()
    }

    fun stopAll() {
        stopDiscovery()
        acceptJob?.cancel()
        beaconJob?.cancel()
        hostTickJob?.cancel()
        clientReadJob?.cancel()
        acceptJob = null
        beaconJob = null
        hostTickJob = null
        clientReadJob = null

        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        try {
            beaconSocket?.close()
        } catch (_: Exception) {
        }
        beaconSocket = null
        closeClientSocket()
        clientWriters.clear()
        hostPlayers.clear()
        _roomState.value = null
        _connecting.value = false
        _damageNotice.value = null
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
