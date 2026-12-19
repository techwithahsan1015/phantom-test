package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class PhantomRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- Profile ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileExists(suggestedName: String?): Result<UserProfile> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) {
                    return Result.success(existing)
                }
            }
            val cleanCallsign = sanitizeCallsign(suggestedName ?: "Operator_${uid.takeLast(4).uppercase()}")
            val payload = mapOf(
                "userId" to uid,
                "callsign" to cleanCallsign,
                "avatarKey" to AvatarOption.PHANTOM.key,
                "level" to 1L,
                "xp" to 0L,
                "wins" to 0L,
                "losses" to 0L,
                "eliminations" to 0L,
                "shotsFired" to 0L,
                "shotsHit" to 0L,
                "soundEnabled" to true,
                "hapticsEnabled" to true,
                "arOverlayIntensity" to 85L,
                "onboardingDone" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            syncLeaderboardEntry(
                uid = uid,
                callsign = cleanCallsign,
                avatarKey = AvatarOption.PHANTOM.key,
                level = 1L,
                xp = 0L,
                wins = 0L,
                eliminations = 0L,
                accuracyPct = 0L
            )
            Result.success(
                UserProfile(
                    id = uid,
                    userId = uid,
                    callsign = cleanCallsign,
                    avatarKey = AvatarOption.PHANTOM.key,
                    level = 1L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun completeOnboarding(): Result<Unit> = updateProfileFields(
        mapOf("onboardingDone" to true)
    )

    suspend fun updateIdentity(callsign: String, avatarKey: String, currentProfile: UserProfile): Result<Unit> {
        val clean = sanitizeCallsign(callsign)
        val validAvatar = AvatarOption.fromKey(avatarKey).key
        val res = updateProfileFields(
            mapOf(
                "callsign" to clean,
                "avatarKey" to validAvatar
            )
        )
        if (res.isSuccess) {
            val uid = auth.currentUser?.uid
            if (uid != null) {
                syncLeaderboardEntry(
                    uid = uid,
                    callsign = clean,
                    avatarKey = validAvatar,
                    level = currentProfile.level,
                    xp = currentProfile.xp,
                    wins = currentProfile.wins,
                    eliminations = currentProfile.eliminations,
                    accuracyPct = currentProfile.accuracyPct.toLong()
                )
            }
        }
        return res
    }

    suspend fun updateSettings(
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
        arOverlayIntensity: Long
    ): Result<Unit> = updateProfileFields(
        mapOf(
            "soundEnabled" to soundEnabled,
            "hapticsEnabled" to hapticsEnabled,
            "arOverlayIntensity" to arOverlayIntensity.coerceIn(20L, 100L)
        )
    )

    private suspend fun updateProfileFields(fields: Map<String, Any>): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val payload = fields + ("updatedAt" to FieldValue.serverTimestamp())
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Match History & Recording Results ---

    fun observeMatchHistory(userId: String): Flow<List<MatchRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/matches"
        emitAll(
            db.collection("users").document(userId).collection("matches")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MatchRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(30)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordMatchResult(
        currentProfile: UserProfile,
        summary: MatchResultSummary
    ): Result<Unit> {
        var docPath = "users/unauthenticated/matches"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("users").document(uid).collection("matches").document()
            val profileRef = db.collection("users").document(uid)
            docPath = matchRef.path

            val newXp = (currentProfile.xp + summary.xpEarned.toLong()).coerceAtMost(10_000_000L)
            val newLevel = ((newXp / 500L) + 1L).coerceIn(1L, 100L)
            val newWins = currentProfile.wins + if (summary.result == "VICTORY") 1L else 0L
            val newLosses = currentProfile.losses + if (summary.result == "DEFEAT") 1L else 0L
            val newElims = currentProfile.eliminations + summary.eliminations.toLong()
            val newShotsFired = currentProfile.shotsFired + summary.shotsFired.toLong()
            val newShotsHit = (currentProfile.shotsHit + summary.shotsHit.toLong()).coerceAtMost(newShotsFired)
            val newAccuracy = if (newShotsFired <= 0L) 0L else ((newShotsHit * 100L) / newShotsFired).coerceIn(0L, 100L)

            val matchPayload = mapOf(
                "userId" to uid,
                "mode" to summary.mode.id,
                "roomCode" to summary.roomCode.take(12),
                "result" to summary.result,
                "eliminations" to summary.eliminations.toLong().coerceIn(0L, 100L),
                "deaths" to summary.deaths.toLong().coerceIn(0L, 100L),
                "accuracyPct" to summary.accuracyPct.toLong().coerceIn(0L, 100L),
                "xpEarned" to summary.xpEarned.toLong().coerceIn(0L, 5000L),
                "durationSec" to summary.durationSec.toLong().coerceIn(0L, 3600L),
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(matchRef, matchPayload)
            batch.update(
                profileRef,
                mapOf(
                    "level" to newLevel,
                    "xp" to newXp,
                    "wins" to newWins,
                    "losses" to newLosses,
                    "eliminations" to newElims,
                    "shotsFired" to newShotsFired,
                    "shotsHit" to newShotsHit,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            syncLeaderboardEntry(
                uid = uid,
                callsign = currentProfile.callsign,
                avatarKey = currentProfile.avatarKey,
                level = newLevel,
                xp = newXp,
                wins = newWins,
                eliminations = newElims,
                accuracyPct = newAccuracy
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Leaderboard ---

    fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "leaderboard"
        emitAll(
            db.collection(path)
                .orderBy("xp", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    private suspend fun syncLeaderboardEntry(
        uid: String,
        callsign: String,
        avatarKey: String,
        level: Long,
        xp: Long,
        wins: Long,
        eliminations: Long,
        accuracyPct: Long
    ) {
        val ref = db.collection("leaderboard").document(uid)
        try {
            val payload = mapOf(
                "userId" to uid,
                "callsign" to sanitizeCallsign(callsign),
                "avatarKey" to AvatarOption.fromKey(avatarKey).key,
                "level" to level.coerceIn(1L, 100L),
                "xp" to xp.coerceIn(0L, 10_000_000L),
                "wins" to wins.coerceIn(0L, 100_000L),
                "eliminations" to eliminations.coerceIn(0L, 1_000_000L),
                "accuracyPct" to accuracyPct.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
        }
    }

    // --- Multiplayer Rooms ---

    fun observeMyRooms(userId: String): Flow<List<BattleRoom>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BattleRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<BattleRoom?> = flow {
        val code = roomCode.uppercase()
        if (code.isBlank()) {
            emit(null)
            return@flow
        }
        val ref = db.collection("rooms").document(code)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(BattleRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    handleFirestoreError(fsError ?: error, OperationType.GET, ref.path)
                    throw error
                }
        )
    }

    fun observeRoomPlayers(roomCode: String, userId: String): Flow<List<RoomPlayer>> = flow {
        val code = roomCode.uppercase()
        if (code.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms/$code/players"
        emitAll(
            db.collection("rooms").document(code).collection("players")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomPlayer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.userId }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoomEvents(roomCode: String, userId: String): Flow<List<MatchEvent>> = flow {
        val code = roomCode.uppercase()
        if (code.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms/$code/events"
        emitAll(
            db.collection("rooms").document(code).collection("events")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MatchEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(30)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        mode: GameMode,
        maxPlayers: Int,
        profile: UserProfile
    ): Result<String> {
        val validMode = if (mode.isMultiplayer) mode else GameMode.PRIVATE_ROOM
        val clampedMax = maxPlayers.coerceIn(2, 4).toLong()
        val roomCode = generateRoomCode()
        val roomRef = db.collection("rooms").document(roomCode)
        return try {
            val uid = requireUserId()
            val playerRef = roomRef.collection("players").document(uid)
            val members = listOf(uid)

            val roomPayload = mapOf(
                "roomCode" to roomCode,
                "hostUid" to uid,
                "mode" to validMode.id,
                "status" to "WAITING",
                "maxPlayers" to clampedMax,
                "memberUids" to members,
                "winnerUid" to "",
                "arenaCalibrated" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val playerPayload = mapOf(
                "userId" to uid,
                "roomCode" to roomCode,
                "memberUids" to members,
                "callsign" to sanitizeCallsign(profile.callsign),
                "avatarKey" to AvatarOption.fromKey(profile.avatarKey).key,
                "ready" to false,
                "connected" to true,
                "hp" to 200L,
                "shield" to 50L,
                "score" to 0L,
                "eliminations" to 0L,
                "posX" to 0.3,
                "posY" to 0.5,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(roomRef, roomPayload)
            batch.set(playerRef, playerPayload)
            batch.commit().await()
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String, profile: UserProfile): Result<String> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length < 4 || code.length > 10) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character Room ID."))
        }
        val roomRef = db.collection("rooms").document(code)
        return try {
            val uid = requireUserId()
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Room $code not found."))
            }
            val room = snap.toObject(BattleRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Room data is invalid."))

            if (uid in room.memberUids) {
                return Result.success(code)
            }
            if (room.status != "WAITING") {
                return Result.failure(IllegalStateException("Match already in progress or finished."))
            }
            if (room.memberUids.size >= room.maxPlayers.toInt()) {
                return Result.failure(IllegalStateException("Room $code is full."))
            }

            val updatedMembers = (room.memberUids + uid).distinct().take(4)
            roomRef.update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val playerRef = roomRef.collection("players").document(uid)
            playerRef.set(
                mapOf(
                    "userId" to uid,
                    "roomCode" to code,
                    "memberUids" to updatedMembers,
                    "callsign" to sanitizeCallsign(profile.callsign),
                    "avatarKey" to AvatarOption.fromKey(profile.avatarKey).key,
                    "ready" to false,
                    "connected" to true,
                    "hp" to 200L,
                    "shield" to 50L,
                    "score" to 0L,
                    "eliminations" to 0L,
                    "posX" to 0.7,
                    "posY" to 0.5,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Sync updated memberUids to existing sibling player docs so rules-aligned queries see everyone
            for (memberUid in room.memberUids) {
                roomRef.collection("players").document(memberUid).update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val eventRef = roomRef.collection("events").document()
            eventRef.set(
                mapOf(
                    "roomCode" to code,
                    "memberUids" to updatedMembers,
                    "shooterUid" to uid,
                    "targetUid" to uid,
                    "damage" to 0L,
                    "eventType" to "JOIN",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, roomRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReady(roomCode: String, isReady: Boolean): Result<Unit> {
        val code = roomCode.uppercase()
        var path = "rooms/$code/players/me"
        return try {
            val uid = requireUserId()
            val ref = db.collection("rooms").document(code).collection("players").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "ready" to isReady,
                    "connected" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomStatus(
        roomCode: String,
        status: String,
        arenaCalibrated: Boolean? = null,
        winnerUid: String? = null
    ): Result<Unit> {
        val code = roomCode.uppercase()
        val ref = db.collection("rooms").document(code)
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (arenaCalibrated != null) payload["arenaCalibrated"] = arenaCalibrated
            if (winnerUid != null) payload["winnerUid"] = winnerUid
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateMyCombatState(
        roomCode: String,
        hp: Int,
        shield: Int,
        score: Int,
        eliminations: Int,
        posX: Double,
        posY: Double
    ): Result<Unit> {
        val code = roomCode.uppercase()
        var path = "rooms/$code/players/me"
        return try {
            val uid = requireUserId()
            val ref = db.collection("rooms").document(code).collection("players").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "hp" to hp.coerceIn(0, 200).toLong(),
                    "shield" to shield.coerceIn(0, 50).toLong(),
                    "score" to score.coerceIn(0, 10000).toLong(),
                    "eliminations" to eliminations.coerceIn(0, 100).toLong(),
                    "posX" to posX.coerceIn(0.0, 1.0),
                    "posY" to posY.coerceIn(0.0, 1.0),
                    "connected" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendHitEvent(
        roomCode: String,
        memberUids: List<String>,
        targetUid: String,
        isElimination: Boolean
    ): Result<Unit> {
        val code = roomCode.uppercase()
        val ref = db.collection("rooms").document(code).collection("events").document()
        return try {
            val uid = requireUserId()
            if (uid == targetUid) return Result.success(Unit)
            ref.set(
                mapOf(
                    "roomCode" to code,
                    "memberUids" to memberUids.take(4),
                    "shooterUid" to uid,
                    "targetUid" to targetUid,
                    "damage" to 20L,
                    "eventType" to if (isElimination) "ELIMINATION" else "HIT",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomCode: String, currentMembers: List<String>): Result<Unit> {
        val code = roomCode.uppercase()
        val roomRef = db.collection("rooms").document(code)
        return try {
            val uid = requireUserId()
            val remaining = currentMembers.filter { it != uid }
            if (remaining.isEmpty()) {
                roomRef.collection("players").document(uid).delete().await()
                roomRef.delete().await()
            } else {
                roomRef.update(
                    mapOf(
                        "memberUids" to remaining,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                roomRef.collection("players").document(uid).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, roomRef.path)
            Result.failure(e)
        }
    }

    private fun sanitizeCallsign(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\- ]"), "").take(24)
        return if (cleaned.length < 2) "Operator" else cleaned
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[Random.nextInt(chars.length)]) }
        }
    }
}
