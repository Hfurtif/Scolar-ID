package com.example.security

import kotlin.math.ceil

/**
 * État persistant combiné du verrouillage d'essai (issu des deux emplacements de stockage).
 */
data class PersistedTrialState(
    val firstUseAtMillis: Long = 0L,
    val maxSeenAtMillis: Long = 0L,
    val activated: Boolean = false,
    val failedAttempts: Int = 0,
    val lockoutLevel: Int = 0,
    val lockoutUntilMillis: Long = 0L
)

enum class TrialLockReason {
    NONE,
    TRIAL_EXPIRED,
    CLOCK_ROLLBACK
}

data class TrialStatus(
    val isActivated: Boolean,
    val isLocked: Boolean,
    val lockReason: TrialLockReason,
    val remainingDays: Int,
    val showExpiryBanner: Boolean,
    val lockoutUntilMillis: Long,
    val failedAttempts: Int
)

/**
 * Logique pure de la période d'essai (7 jours), détection du recul d'horloge (> 1 heure)
 * et limitation des tentatives (5 erreurs -> 5 min, puis 15 min, puis 60 min).
 */
object TrialLogic {
    const val MILLIS_PER_MINUTE = 60_000L
    const val MILLIS_PER_HOUR = 3_600_000L
    const val MILLIS_PER_DAY = 86_400_000L

    const val TRIAL_DURATION_DAYS = 7
    const val TRIAL_DURATION_MILLIS = TRIAL_DURATION_DAYS * MILLIS_PER_DAY
    const val CLOCK_ROLLBACK_TOLERANCE_MILLIS = MILLIS_PER_HOUR
    const val BANNER_THRESHOLD_DAYS = 2

    const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
    private val LOCKOUT_DURATIONS_MILLIS = longArrayOf(
        5L * MILLIS_PER_MINUTE,
        15L * MILLIS_PER_MINUTE,
        60L * MILLIS_PER_MINUTE
    )

    /**
     * Fusionne de manière défensive les états lus depuis deux sources indépendantes :
     * - plus ancienne date de première utilisation (strictement > 0)
     * - plus grande date jamais observée
     * - activated = true si activé dans l'un ou l'autre emplacement
     * - état anti-force brute le plus strict
     */
    fun mergeStates(primary: PersistedTrialState, secondary: PersistedTrialState): PersistedTrialState {
        val mergedFirstUse = when {
            primary.firstUseAtMillis > 0L && secondary.firstUseAtMillis > 0L ->
                minOf(primary.firstUseAtMillis, secondary.firstUseAtMillis)
            primary.firstUseAtMillis > 0L -> primary.firstUseAtMillis
            else -> secondary.firstUseAtMillis
        }
        val mergedMaxSeen = maxOf(primary.maxSeenAtMillis, secondary.maxSeenAtMillis)
        val mergedActivated = primary.activated || secondary.activated
        val mergedLockoutLevel = maxOf(primary.lockoutLevel, secondary.lockoutLevel)
        val mergedLockoutUntil = maxOf(primary.lockoutUntilMillis, secondary.lockoutUntilMillis)
        val mergedAttempts = if (mergedLockoutLevel > maxOf(primary.lockoutLevel, secondary.lockoutLevel)) {
            0
        } else {
            maxOf(primary.failedAttempts, secondary.failedAttempts)
        }
        return PersistedTrialState(
            firstUseAtMillis = mergedFirstUse,
            maxSeenAtMillis = mergedMaxSeen,
            activated = mergedActivated,
            failedAttempts = mergedAttempts,
            lockoutLevel = mergedLockoutLevel,
            lockoutUntilMillis = mergedLockoutUntil
        )
    }

    /**
     * Calcule le nouvel état en intégrant l'horodate actuelle (en initialisant firstUseAt si absent).
     */
    fun advanceClock(state: PersistedTrialState, nowMillis: Long): PersistedTrialState {
        val firstUse = if (state.firstUseAtMillis > 0L) state.firstUseAtMillis else nowMillis
        val maxSeen = maxOf(state.maxSeenAtMillis, maxOf(firstUse, nowMillis))
        return state.copy(
            firstUseAtMillis = firstUse,
            maxSeenAtMillis = maxSeen
        )
    }

    fun isClockRolledBack(state: PersistedTrialState, nowMillis: Long): Boolean {
        if (state.maxSeenAtMillis <= 0L) return false
        return (state.maxSeenAtMillis - nowMillis) > CLOCK_ROLLBACK_TOLERANCE_MILLIS
    }

    fun computeRemainingDays(firstUseAtMillis: Long, nowMillis: Long): Int {
        if (firstUseAtMillis <= 0L) return TRIAL_DURATION_DAYS
        val elapsed = (nowMillis - firstUseAtMillis).coerceAtLeast(0L)
        val remainingMillis = TRIAL_DURATION_MILLIS - elapsed
        if (remainingMillis <= 0L) return 0
        return ceil(remainingMillis.toDouble() / MILLIS_PER_DAY.toDouble())
            .toInt()
            .coerceIn(1, TRIAL_DURATION_DAYS)
    }

    fun evaluate(state: PersistedTrialState, nowMillis: Long): TrialStatus {
        if (state.activated) {
            return TrialStatus(
                isActivated = true,
                isLocked = false,
                lockReason = TrialLockReason.NONE,
                remainingDays = 0,
                showExpiryBanner = false,
                lockoutUntilMillis = 0L,
                failedAttempts = 0
            )
        }

        val rollback = isClockRolledBack(state, nowMillis)
        val effectiveFirstUse = if (state.firstUseAtMillis > 0L) state.firstUseAtMillis else nowMillis
        val referenceNow = maxOf(nowMillis, state.maxSeenAtMillis)
        val elapsed = (referenceNow - effectiveFirstUse).coerceAtLeast(0L)
        val expired = elapsed >= TRIAL_DURATION_MILLIS
        val remainingDays = if (rollback || expired) 0 else computeRemainingDays(effectiveFirstUse, referenceNow)
        val isLocked = rollback || expired
        val reason = when {
            rollback -> TrialLockReason.CLOCK_ROLLBACK
            expired -> TrialLockReason.TRIAL_EXPIRED
            else -> TrialLockReason.NONE
        }

        return TrialStatus(
            isActivated = false,
            isLocked = isLocked,
            lockReason = reason,
            remainingDays = remainingDays,
            showExpiryBanner = !isLocked && remainingDays in 1..BANNER_THRESHOLD_DAYS,
            lockoutUntilMillis = state.lockoutUntilMillis.takeIf { it > nowMillis } ?: 0L,
            failedAttempts = state.failedAttempts
        )
    }

    fun isRateLimited(state: PersistedTrialState, nowMillis: Long): Boolean {
        return state.lockoutUntilMillis > nowMillis
    }

    fun remainingLockoutSeconds(lockoutUntilMillis: Long, nowMillis: Long): Long {
        val diff = lockoutUntilMillis - nowMillis
        if (diff <= 0L) return 0L
        return ceil(diff.toDouble() / 1000.0).toLong()
    }

    fun lockoutDurationForLevel(completedSeriesLevel: Int): Long {
        if (completedSeriesLevel <= 0) return 0L
        val idx = (completedSeriesLevel - 1).coerceIn(0, LOCKOUT_DURATIONS_MILLIS.lastIndex)
        return LOCKOUT_DURATIONS_MILLIS[idx]
    }

    /**
     * Enregistre une tentative erronée. Au bout de 5 erreurs consécutives,
     * applique un blocage de 5 min, puis 15 min, puis 60 min pour les séries suivantes.
     */
    fun recordFailedAttempt(state: PersistedTrialState, nowMillis: Long): PersistedTrialState {
        if (isRateLimited(state, nowMillis)) return state
        val newAttempts = state.failedAttempts + 1
        return if (newAttempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
            val nextLevel = state.lockoutLevel + 1
            val duration = lockoutDurationForLevel(nextLevel)
            state.copy(
                failedAttempts = 0,
                lockoutLevel = nextLevel,
                lockoutUntilMillis = nowMillis + duration
            )
        } else {
            state.copy(failedAttempts = newAttempts)
        }
    }

    fun recordSuccessfulActivation(state: PersistedTrialState, nowMillis: Long): PersistedTrialState {
        return state.copy(
            activated = true,
            failedAttempts = 0,
            lockoutLevel = 0,
            lockoutUntilMillis = 0L,
            maxSeenAtMillis = maxOf(state.maxSeenAtMillis, nowMillis)
        )
    }
}
