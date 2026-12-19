package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GameMode(
    val id: String,
    val label: String,
    val subtitle: String,
    val defaultMaxPlayers: Int,
    val isMultiplayer: Boolean
) {
    PRACTICE("PRACTICE", "Practice Mode", "Solo AR combat drills vs tactical bots", 1, false),
    DUEL_1V1("DUEL_1V1", "1v1 Duel", "Head-to-head tactical shootout", 2, true),
    FREE_FOR_ALL("FREE_FOR_ALL", "Free For All", "Every operator fights for supremacy", 4, true),
    TEAM_BATTLE("TEAM_BATTLE", "Team Battle", "2v2 coordinated squad strike", 4, true),
    PRIVATE_ROOM("PRIVATE_ROOM", "Private Room", "Custom squad lobby by Room ID", 4, true);

    companion object {
        fun fromId(raw: String?): GameMode =
            entries.firstOrNull { it.id == raw } ?: PRACTICE
    }
}

enum class AvatarOption(
    val key: String,
    val displayName: String,
    val roleTag: String
) {
    PHANTOM("phantom", "Phantom", "RECON"),
    VIPER("viper", "Viper", "ASSAULT"),
    GHOST("ghost", "Ghost", "STEALTH"),
    TITAN("titan", "Titan", "AEGIS");

    companion object {
        fun fromKey(raw: String?): AvatarOption =
            entries.firstOrNull { it.key == raw } ?: PHANTOM
    }
}

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val progressLabel: String
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Operator",
    val avatarKey: String = "phantom",
    val level: Long = 1L,
    val xp: Long = 0L,
    val wins: Long = 0L,
    val losses: Long = 0L,
    val eliminations: Long = 0L,
    val shotsFired: Long = 0L,
    val shotsHit: Long = 0L,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val arOverlayIntensity: Long = 85L,
    val onboardingDone: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val accuracyPct: Int
        get() = if (shotsFired <= 0L) 0 else ((shotsHit * 100L) / shotsFired).toInt().coerceIn(0, 100)

    val xpIntoLevel: Long
        get() = xp % 500L

    val xpProgressFraction: Float
        get() = (xpIntoLevel.toFloat() / 500f).coerceIn(0f, 1f)

    fun achievements(): List<Achievement> = listOf(
        Achievement(
            id = "first_strike",
            title = "First Strike",
            description = "Eliminate your first virtual target",
            unlocked = eliminations >= 1L,
            progressLabel = "${eliminations.coerceAtMost(1L)}/1"
        ),
        Achievement(
            id = "sharpshooter",
            title = "Sharpshooter",
            description = "Achieve 50%+ overall accuracy",
            unlocked = shotsFired >= 10L && accuracyPct >= 50,
            progressLabel = "$accuracyPct%"
        ),
        Achievement(
            id = "apex_hunter",
            title = "Apex Hunter",
            description = "Secure 10 virtual eliminations",
            unlocked = eliminations >= 10L,
            progressLabel = "${eliminations.coerceAtMost(10L)}/10"
        ),
        Achievement(
            id = "victor",
            title = "Arena Victor",
            description = "Win 3 tactical battles",
            unlocked = wins >= 3L,
            progressLabel = "${wins.coerceAtMost(3L)}/3"
        ),
        Achievement(
            id = "veteran",
            title = "Rank V Operator",
            description = "Reach Operator Level 5",
            unlocked = level >= 5L,
            progressLabel = "LV ${level.coerceAtMost(5L)}/5"
        ),
        Achievement(
            id = "tactician",
            title = "Trigger Discipline",
            description = "Land 25 confirmed virtual hits",
            unlocked = shotsHit >= 25L,
            progressLabel = "${shotsHit.coerceAtMost(25L)}/25"
        )
    )
}

@Keep
@IgnoreExtraProperties
data class MatchRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = "PRACTICE",
    val roomCode: String = "",
    val result: String = "VICTORY",
    val eliminations: Long = 0L,
    val deaths: Long = 0L,
    val accuracyPct: Long = 0L,
    val xpEarned: Long = 0L,
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Operator",
    val avatarKey: String = "phantom",
    val level: Long = 1L,
    val xp: Long = 0L,
    val wins: Long = 0L,
    val eliminations: Long = 0L,
    val accuracyPct: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BattleRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostUid: String = "",
    val mode: String = "PRIVATE_ROOM",
    val status: String = "WAITING",
    val maxPlayers: Long = 4L,
    val memberUids: List<String> = emptyList(),
    val winnerUid: String = "",
    val arenaCalibrated: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomPlayer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomCode: String = "",
    val memberUids: List<String> = emptyList(),
    val callsign: String = "Operator",
    val avatarKey: String = "phantom",
    val ready: Boolean = false,
    val connected: Boolean = true,
    val hp: Long = 200L,
    val shield: Long = 50L,
    val score: Long = 0L,
    val eliminations: Long = 0L,
    val posX: Double = 0.5,
    val posY: Double = 0.5,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchEvent(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val memberUids: List<String> = emptyList(),
    val shooterUid: String = "",
    val targetUid: String = "",
    val damage: Long = 20L,
    val eventType: String = "HIT",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class MatchResultSummary(
    val mode: GameMode,
    val roomCode: String,
    val result: String, // VICTORY, DEFEAT, DRAW
    val eliminations: Int,
    val deaths: Int,
    val shotsFired: Int,
    val shotsHit: Int,
    val damageDealt: Int,
    val durationSec: Int,
    val xpEarned: Int,
    val previousLevel: Int,
    val newLevel: Int,
    val isMultiplayer: Boolean
) {
    val accuracyPct: Int
        get() = if (shotsFired <= 0) 0 else ((shotsHit * 100) / shotsFired).coerceIn(0, 100)
}
