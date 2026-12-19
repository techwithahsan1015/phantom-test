package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BattleRoom
import com.example.data.GameMode
import com.example.data.LeaderboardEntry
import com.example.data.MatchEvent
import com.example.data.MatchRecord
import com.example.data.MatchResultSummary
import com.example.data.PhantomRepository
import com.example.data.RoomPlayer
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.unwrapFirestoreError
import com.example.game.ArBattleEngine
import com.example.game.BattleAudioEngine
import com.example.game.BattleFeedBanner
import com.example.game.BattleHudState
import com.example.game.ProjectileTracer
import com.example.game.SimulatedArenaAnchor
import com.example.game.VirtualTarget
import com.example.game.WeaponType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

class PhantomViewModel(
    private val repository: PhantomRepository,
    val currentUserId: String,
    private val displayNameHint: String?
) : ViewModel() {

    val audioEngine = BattleAudioEngine()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _anchor = MutableStateFlow(SimulatedArenaAnchor())
    val anchor: StateFlow<SimulatedArenaAnchor> = _anchor.asStateFlow()

    private val _pendingBattleMode = MutableStateFlow(GameMode.PRACTICE)
    val pendingBattleMode: StateFlow<GameMode> = _pendingBattleMode.asStateFlow()

    private val _activeRoomCode = MutableStateFlow("")
    val activeRoomCode: StateFlow<String> = _activeRoomCode.asStateFlow()

    private val _activeRoom = MutableStateFlow<BattleRoom?>(null)
    val activeRoom: StateFlow<BattleRoom?> = _activeRoom.asStateFlow()

    private val _roomPlayers = MutableStateFlow<List<RoomPlayer>>(emptyList())
    val roomPlayers: StateFlow<List<RoomPlayer>> = _roomPlayers.asStateFlow()

    private val _roomEvents = MutableStateFlow<List<MatchEvent>>(emptyList())
    val roomEvents: StateFlow<List<MatchEvent>> = _roomEvents.asStateFlow()

    private val _battleState = MutableStateFlow(BattleHudState())
    val battleState: StateFlow<BattleHudState> = _battleState.asStateFlow()

    private val _lastResult = MutableStateFlow<MatchResultSummary?>(null)
    val lastResult: StateFlow<MatchResultSummary?> = _lastResult.asStateFlow()

    private val _cameraGranted = MutableStateFlow(false)
    val cameraGranted: StateFlow<Boolean> = _cameraGranted.asStateFlow()

    private var roomObserveJob: Job? = null
    private var battleLoopJob: Job? = null
    private var lastShotTimeMs: Long = 0L
    private var reloadStartMs: Long = 0L
    private var matchStartMs: Long = 0L
    private var tracerIdSeq: Long = 0L
    private var bannerIdSeq: Long = 0L
    private val processedEventIds = mutableSetOf<String>()
    private var resultPersistedForMatch = false
    private val weaponMagAmmo = mutableMapOf<WeaponType, Int>().apply {
        WeaponType.entries.forEach { put(it, it.maxAmmo) }
    }

    val profileState: StateFlow<UiState<UserProfile>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile>> { profile ->
            if (profile != null) {
                audioEngine.enabled = profile.soundEnabled
                UiState.Success(profile)
            } else {
                UiState.Loading
            }
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load operator profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val matchHistoryState: StateFlow<UiState<List<MatchRecord>>> =
        repository.observeMatchHistory(currentUserId)
            .map<List<MatchRecord>, UiState<List<MatchRecord>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                emit(UiState.Error((fsError ?: error).message ?: "Failed to load match history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        repository.observeLeaderboard()
            .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                emit(UiState.Error((fsError ?: error).message ?: "Failed to load leaderboard"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val myRoomsState: StateFlow<UiState<List<BattleRoom>>> =
        repository.observeMyRooms(currentUserId)
            .map<List<BattleRoom>, UiState<List<BattleRoom>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                emit(UiState.Error((fsError ?: error).message ?: "Failed to load rooms"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    init {
        viewModelScope.launch {
            repository.ensureProfileExists(displayNameHint)
                .onFailure { _toastMessage.value = "Syncing profile failed: ${it.message}" }
        }
    }

    private fun currentProfileOrDefault(): UserProfile =
        (profileState.value as? UiState.Success)?.data
            ?: UserProfile(id = currentUserId, userId = currentUserId, callsign = displayNameHint ?: "Operator")

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun setCameraGranted(granted: Boolean) {
        _cameraGranted.value = granted
        _battleState.update { it.copy(cameraActive = granted) }
    }

    fun setPendingMode(mode: GameMode) {
        _pendingBattleMode.value = mode
    }

    fun markOnboardingDone() {
        viewModelScope.launch {
            repository.completeOnboarding()
        }
    }

    fun updateIdentity(callsign: String, avatarKey: String) {
        val current = currentProfileOrDefault()
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateIdentity(callsign, avatarKey, current)
            _isBusy.value = false
            res.onSuccess { _toastMessage.value = "Operator identity synced" }
                .onFailure { _toastMessage.value = it.message ?: "Update failed" }
        }
    }

    fun updateSettings(soundEnabled: Boolean, hapticsEnabled: Boolean, overlayIntensity: Int) {
        audioEngine.enabled = soundEnabled
        viewModelScope.launch {
            repository.updateSettings(soundEnabled, hapticsEnabled, overlayIntensity.toLong())
                .onFailure { _toastMessage.value = it.message ?: "Failed to save settings" }
        }
    }

    fun updateCalibration(
        yawOffset: Float,
        pitchOffset: Float,
        scale: Float,
        qrLocked: Boolean
    ) {
        _anchor.value = SimulatedArenaAnchor(
            yawOffsetDeg = yawOffset,
            pitchOffsetDeg = pitchOffset,
            scaleFactor = scale,
            qrLocked = qrLocked
        )
        val code = _activeRoomCode.value
        val room = _activeRoom.value
        if (qrLocked && code.isNotBlank() && room?.hostUid == currentUserId && room.status != "FINISHED") {
            viewModelScope.launch {
                repository.updateRoomStatus(code, status = room.status, arenaCalibrated = true)
            }
        }
    }

    // --- Multiplayer Rooms ---

    fun createRoom(mode: GameMode, maxPlayers: Int, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createRoom(mode, maxPlayers, currentProfileOrDefault())
            _isBusy.value = false
            res.onSuccess { code ->
                attachToRoom(code)
                onCreated(code)
            }.onFailure {
                _toastMessage.value = it.message ?: "Could not create room"
            }
        }
    }

    fun joinRoom(roomCode: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.joinRoom(roomCode, currentProfileOrDefault())
            _isBusy.value = false
            res.onSuccess { code ->
                attachToRoom(code)
                onJoined(code)
            }.onFailure {
                _toastMessage.value = it.message ?: "Could not join room"
            }
        }
    }

    fun attachToRoom(roomCode: String) {
        val normalized = roomCode.uppercase()
        if (_activeRoomCode.value == normalized && roomObserveJob?.isActive == true) return
        _activeRoomCode.value = normalized
        processedEventIds.clear()
        roomObserveJob?.cancel()
        roomObserveJob = viewModelScope.launch {
            launch {
                repository.observeRoom(normalized)
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        _toastMessage.value = "Room sync lost: ${(fsError ?: error).message}"
                    }
                    .collect { room ->
                        _activeRoom.value = room
                        if (room != null && room.status == "FINISHED" && !_battleState.value.matchFinished &&
                            _battleState.value.roomCode == normalized
                        ) {
                            finishMatch(
                                won = room.winnerUid == currentUserId,
                                label = if (room.winnerUid == currentUserId) "VICTORY" else "DEFEAT"
                            )
                        }
                    }
            }
            launch {
                repository.observeRoomPlayers(normalized, currentUserId)
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                    }
                    .collect { players ->
                        _roomPlayers.value = players
                        if (_battleState.value.roomCode == normalized && players.size > 1) {
                            _battleState.update { hud ->
                                hud.copy(
                                    targets = ArBattleEngine.syncRemotePlayers(
                                        existing = hud.targets,
                                        remotePlayers = players,
                                        myUid = currentUserId
                                    )
                                )
                            }
                        }
                    }
            }
            launch {
                repository.observeRoomEvents(normalized, currentUserId)
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                    }
                    .collect { events ->
                        _roomEvents.value = events
                        processIncomingCombatEvents(events, normalized)
                    }
            }
        }
    }

    private fun processIncomingCombatEvents(events: List<MatchEvent>, roomCode: String) {
        val hud = _battleState.value
        if (hud.roomCode != roomCode || hud.matchFinished) return
        events.forEach { ev ->
            if (ev.id.isNotBlank() && processedEventIds.add(ev.id)) {
                if ((ev.eventType == "HIT" || ev.eventType == "ELIMINATION") &&
                    ev.targetUid == currentUserId &&
                    ev.shooterUid != currentUserId
                ) {
                    applyLocalDamage(damage = ev.damage.toInt().coerceAtLeast(20), attackerLabel = "ENEMY HIT")
                }
            }
        }
    }

    fun toggleReady() {
        val code = _activeRoomCode.value
        if (code.isBlank()) return
        val me = _roomPlayers.value.firstOrNull { it.userId == currentUserId }
        val nextReady = !(me?.ready ?: false)
        viewModelScope.launch {
            repository.toggleReady(code, nextReady)
                .onFailure { _toastMessage.value = it.message ?: "Failed to update status" }
        }
    }

    fun startRoomMatch(onStart: () -> Unit) {
        val code = _activeRoomCode.value
        val room = _activeRoom.value ?: return
        _pendingBattleMode.value = GameMode.fromId(room.mode)
        viewModelScope.launch {
            if (room.hostUid == currentUserId && room.status != "ACTIVE") {
                repository.updateRoomStatus(code, status = "ACTIVE")
                    .onFailure { _toastMessage.value = it.message ?: "Failed to start match" }
            }
            onStart()
        }
    }

    fun leaveCurrentRoom(onDone: () -> Unit) {
        val code = _activeRoomCode.value
        val members = _activeRoom.value?.memberUids ?: emptyList()
        roomObserveJob?.cancel()
        _activeRoomCode.value = ""
        _activeRoom.value = null
        _roomPlayers.value = emptyList()
        _roomEvents.value = emptyList()
        if (code.isBlank()) {
            onDone()
            return
        }
        viewModelScope.launch {
            repository.leaveRoom(code, members)
            onDone()
        }
    }

    // --- AR Battle Simulation & Controls ---

    fun startBattle(mode: GameMode, roomCode: String = "") {
        stopBattleLoop()
        resultPersistedForMatch = false
        lastShotTimeMs = 0L
        reloadStartMs = 0L
        matchStartMs = System.currentTimeMillis()
        processedEventIds.clear()

        val remoteTargets = if (roomCode.isNotBlank() && _roomPlayers.value.size > 1) {
            ArBattleEngine.syncRemotePlayers(emptyList(), _roomPlayers.value, currentUserId)
        } else {
            emptyList()
        }

        val initialTargets = if (remoteTargets.isNotEmpty()) {
            remoteTargets
        } else {
            ArBattleEngine.spawnPracticeTargets(
                count = when (mode) {
                    GameMode.DUEL_1V1 -> 1
                    GameMode.FREE_FOR_ALL -> 3
                    else -> 3
                }
            )
        }

        val goal = if (mode == GameMode.DUEL_1V1) 1 else 5
        _battleState.value = BattleHudState(
            mode = mode,
            roomCode = roomCode,
            targets = initialTargets,
            targetGoal = goal,
            cameraActive = _cameraGranted.value,
            anchorLabel = _anchor.value.anchorModeLabel
        )

        if (roomCode.isNotBlank()) {
            viewModelScope.launch {
                repository.updateMyCombatState(
                    roomCode = roomCode,
                    hp = VirtualTarget.MAX_HP,
                    shield = VirtualTarget.MAX_SHIELD,
                    score = 0,
                    eliminations = 0,
                    posX = 0.5,
                    posY = 0.5
                )
            }
        }

        battleLoopJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            var lastBotAttackMs = System.currentTimeMillis() + 3600L
            while (isActive) {
                val now = System.currentTimeMillis()
                val dt = ((now - lastTick).coerceIn(16L, 120L)) / 1000f
                lastTick = now

                val current = _battleState.value
                if (current.matchFinished) break

                // Reload progress
                val stillReloading = current.reloading
                val reloadProg = if (stillReloading) {
                    ((now - reloadStartMs).toFloat() / current.selectedWeapon.reloadMs).coerceIn(0f, 1f)
                } else 0f
                val finishedReload = stillReloading && reloadProg >= 1f
                if (finishedReload) {
                    weaponMagAmmo[current.selectedWeapon] = current.maxAmmo
                }

                // Cooldown ring
                val cdRemain = (current.selectedWeapon.cooldownMs - (now - lastShotTimeMs)).coerceAtLeast(0L)
                val cdFraction = cdRemain.toFloat() / current.selectedWeapon.cooldownMs

                // Decay hit marker & damage flash & tracers
                val newHitAlpha = (current.hitMarkerAlpha - dt * 3.8f).coerceAtLeast(0f)
                val newDmgAlpha = (current.damageFlashAlpha - dt * 2.6f).coerceAtLeast(0f)
                val activeTracers = current.tracers.filter { now - it.createdAtMs < 240L }
                val activeBanner = current.feedBanner?.takeIf { now - it.createdAtMs < 2200L }

                val steppedTargets = ArBattleEngine.stepTargets(
                    targets = current.targets,
                    dtSec = dt,
                    nowMs = now,
                    aimSlowdown = current.aimDownSights
                )

                _battleState.update { hud ->
                    hud.copy(
                        targets = steppedTargets,
                        ammo = if (finishedReload) hud.maxAmmo else hud.ammo,
                        reloading = if (finishedReload) false else hud.reloading,
                        reloadProgress = if (finishedReload) 0f else reloadProg,
                        cooldownFraction = cdFraction,
                        hitMarkerAlpha = newHitAlpha,
                        damageFlashAlpha = newDmgAlpha,
                        tracers = activeTracers,
                        feedBanner = activeBanner,
                        elapsedSec = ((now - matchStartMs) / 1000L).toInt()
                    )
                }

                // Simulated bot counter-fire only when fighting virtual practice targets (no live opponent)
                val hasRemoteOpponent = steppedTargets.any { it.isRemotePlayer }
                if (!hasRemoteOpponent && steppedTargets.any { !it.eliminated } && now >= lastBotAttackMs) {
                    lastBotAttackMs = now + Random.nextLong(2900L, 4800L)
                    if (Random.nextFloat() < 0.65f) {
                        applyLocalDamage(damage = VirtualTarget.DAMAGE_PER_HIT, attackerLabel = "BOT COUNTERFIRE")
                    }
                }

                delay(33L)
            }
        }
    }

    fun toggleAim() {
        _battleState.update { it.copy(aimDownSights = !it.aimDownSights) }
    }

    fun selectWeapon(weapon: WeaponType) {
        val current = _battleState.value
        if (current.selectedWeapon == weapon) return
        weaponMagAmmo[current.selectedWeapon] = current.ammo
        val restoredAmmo = (weaponMagAmmo[weapon] ?: weapon.maxAmmo).coerceIn(0, weapon.maxAmmo)
        audioEngine.playReload()
        _battleState.update {
            it.copy(
                selectedWeapon = weapon,
                ammo = restoredAmmo,
                maxAmmo = weapon.maxAmmo,
                reloading = false,
                reloadProgress = 0f,
                cooldownFraction = 0f,
                feedBanner = BattleFeedBanner(
                    id = ++bannerIdSeq,
                    text = "${weapon.displayName} [${weapon.rangeTag}]",
                    isCritical = false,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun triggerReload() {
        val hud = _battleState.value
        if (hud.reloading || hud.ammo >= hud.maxAmmo || hud.matchFinished) return
        reloadStartMs = System.currentTimeMillis()
        audioEngine.playReload()
        _battleState.update { it.copy(reloading = true, reloadProgress = 0f) }
    }

    /**
     * Fires a virtual pulse round at the normalized reticle position.
     * Can also be tapped with custom target coordinates when aiming on screen.
     */
    fun fireAt(reticleX: Float = 0.5f, reticleY: Float = 0.44f): Boolean {
        val now = System.currentTimeMillis()
        val hud = _battleState.value
        if (hud.matchFinished || hud.reloading) return false
        if (now - lastShotTimeMs < hud.selectedWeapon.cooldownMs) return false
        if (hud.ammo <= 0) {
            audioEngine.playEmptyClick()
            triggerReload()
            return false
        }

        lastShotTimeMs = now
        val target = ArBattleEngine.findTargetInCrosshair(
            targets = hud.targets,
            reticleX = reticleX,
            reticleY = reticleY,
            aimDownSights = hud.aimDownSights
        )

        val wasHit = target != null
        var wasElim = false
        var newTargets = hud.targets
        var newElims = hud.eliminations
        var newDamageDealt = hud.damageDealt
        var newBanner = hud.feedBanner

        if (target != null) {
            val (nextHp, nextShield) = ArBattleEngine.applyDamage(
                hp = target.hp,
                shield = target.shield,
                damage = VirtualTarget.DAMAGE_PER_HIT
            )
            wasElim = nextHp <= 0
            newDamageDealt += VirtualTarget.DAMAGE_PER_HIT
            if (wasElim) {
                newElims += 1
                audioEngine.playElimination()
                newBanner = BattleFeedBanner(
                    id = ++bannerIdSeq,
                    text = "ELIMINATED ${target.callsign}",
                    isCritical = true,
                    createdAtMs = now
                )
            } else {
                audioEngine.playHitConfirm()
                newBanner = BattleFeedBanner(
                    id = ++bannerIdSeq,
                    text = "-20 HIT · ${target.callsign}",
                    isCritical = false,
                    createdAtMs = now
                )
            }

            newTargets = hud.targets.map {
                if (it.id == target.id) {
                    it.copy(
                        hp = nextHp,
                        shield = nextShield,
                        lastHitAtMs = now,
                        eliminated = wasElim,
                        respawnAtMs = if (wasElim && !it.isRemotePlayer) now + 2200L else 0L
                    )
                } else it
            }

            // Sync hit event to Firestore if playing in a multiplayer room with a live remote player
            if (target.isRemotePlayer && hud.roomCode.isNotBlank()) {
                val members = _activeRoom.value?.memberUids ?: listOf(currentUserId, target.id)
                viewModelScope.launch {
                    repository.sendHitEvent(
                        roomCode = hud.roomCode,
                        memberUids = members,
                        targetUid = target.id,
                        isElimination = wasElim
                    )
                    repository.updateMyCombatState(
                        roomCode = hud.roomCode,
                        hp = hud.playerHp,
                        shield = hud.playerShield,
                        score = newDamageDealt,
                        eliminations = newElims,
                        posX = reticleX.toDouble(),
                        posY = reticleY.toDouble()
                    )
                }
            }
        } else {
            audioEngine.playLaserShot()
        }

        val tracer = ProjectileTracer(
            id = ++tracerIdSeq,
            targetNormX = target?.normX ?: reticleX,
            targetNormY = target?.normY ?: reticleY,
            hit = wasHit,
            createdAtMs = now
        )

        val remainingAmmo = hud.ammo - 1
        _battleState.update {
            it.copy(
                ammo = remainingAmmo,
                targets = newTargets,
                tracers = it.tracers + tracer,
                hitMarkerAlpha = if (wasHit) 1f else it.hitMarkerAlpha,
                hitMarkerWasElimination = wasElim,
                shotsFired = it.shotsFired + 1,
                shotsHit = it.shotsHit + if (wasHit) 1 else 0,
                eliminations = newElims,
                damageDealt = newDamageDealt,
                feedBanner = newBanner
            )
        }

        if (remainingAmmo == 0) {
            triggerReload()
        }

        if (newElims >= hud.targetGoal) {
            finishMatch(won = true, label = "VICTORY")
        }
        return wasHit
    }

    private fun applyLocalDamage(damage: Int, attackerLabel: String) {
        val hud = _battleState.value
        if (hud.matchFinished) return
        val now = System.currentTimeMillis()
        val (newHp, newShield) = ArBattleEngine.applyDamage(hud.playerHp, hud.playerShield, damage)
        audioEngine.playDamageTaken()
        val eliminated = newHp <= 0

        _battleState.update {
            it.copy(
                playerHp = newHp,
                playerShield = newShield,
                damageFlashAlpha = 0.9f,
                deaths = if (eliminated) it.deaths + 1 else it.deaths,
                feedBanner = BattleFeedBanner(
                    id = ++bannerIdSeq,
                    text = if (eliminated) "SHIELD & HP DEPLETED" else "$attackerLabel -$damage",
                    isCritical = true,
                    createdAtMs = now
                )
            )
        }

        if (hud.roomCode.isNotBlank()) {
            viewModelScope.launch {
                repository.updateMyCombatState(
                    roomCode = hud.roomCode,
                    hp = newHp,
                    shield = newShield,
                    score = hud.damageDealt,
                    eliminations = hud.eliminations,
                    posX = 0.5,
                    posY = 0.5
                )
            }
        }

        if (eliminated) {
            finishMatch(won = false, label = "DEFEAT")
        }
    }

    fun endBattleEarly() {
        val hud = _battleState.value
        if (!hud.matchFinished) {
            val won = hud.eliminations >= hud.targetGoal || hud.eliminations >= 2
            finishMatch(won = won, label = if (won) "VICTORY" else "DEFEAT")
        }
    }

    private fun finishMatch(won: Boolean, label: String) {
        if (resultPersistedForMatch) return
        resultPersistedForMatch = true
        battleLoopJob?.cancel()

        val hud = _battleState.value
        val profile = currentProfileOrDefault()
        val xpEarned = (if (won) 180 else 75) + (hud.eliminations * 45) + (hud.accuracyPct / 2)
        val prevLevel = profile.level.toInt()
        val newLevel = (((profile.xp + xpEarned.toLong()) / 500L) + 1L).toInt().coerceIn(1, 100)

        val summary = MatchResultSummary(
            mode = hud.mode,
            roomCode = hud.roomCode,
            result = label,
            eliminations = hud.eliminations,
            deaths = hud.deaths,
            shotsFired = hud.shotsFired,
            shotsHit = hud.shotsHit,
            damageDealt = hud.damageDealt,
            durationSec = hud.elapsedSec.coerceAtLeast(1),
            xpEarned = xpEarned,
            previousLevel = prevLevel,
            newLevel = newLevel,
            isMultiplayer = hud.roomCode.isNotBlank() && hud.targets.any { it.isRemotePlayer }
        )

        _lastResult.value = summary
        _battleState.update { it.copy(matchFinished = true, winnerLabel = label) }

        viewModelScope.launch {
            repository.recordMatchResult(profile, summary)
            if (hud.roomCode.isNotBlank() && won) {
                repository.updateRoomStatus(hud.roomCode, status = "FINISHED", winnerUid = currentUserId)
            }
        }
    }

    fun stopBattleLoop() {
        battleLoopJob?.cancel()
        battleLoopJob = null
    }

    override fun onCleared() {
        super.onCleared()
        roomObserveJob?.cancel()
        battleLoopJob?.cancel()
    }
}
