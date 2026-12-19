package com.example

import com.example.security.PersistedTrialState
import com.example.security.TrialCodeVerifier
import com.example.security.TrialLockReason
import com.example.security.TrialLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrialSecurityUnitTest {

    private val baseTime = 1_766_000_000_000L // fixe pour des tests déterministes

    @Test
    fun remainingDaysAndBannerFollowSevenDayWindow() {
        val initial = PersistedTrialState(firstUseAtMillis = baseTime, maxSeenAtMillis = baseTime)

        val day0 = TrialLogic.evaluate(initial, baseTime)
        assertFalse(day0.isLocked)
        assertEquals(7, day0.remainingDays)
        assertFalse(day0.showExpiryBanner)

        val day5 = TrialLogic.evaluate(initial, baseTime + 5L * TrialLogic.MILLIS_PER_DAY)
        assertFalse(day5.isLocked)
        assertEquals(2, day5.remainingDays)
        assertTrue(day5.showExpiryBanner)

        val day6Half = TrialLogic.evaluate(
            initial,
            baseTime + 6L * TrialLogic.MILLIS_PER_DAY + 12L * TrialLogic.MILLIS_PER_HOUR
        )
        assertFalse(day6Half.isLocked)
        assertEquals(1, day6Half.remainingDays)
        assertTrue(day6Half.showExpiryBanner)

        val day7 = TrialLogic.evaluate(initial, baseTime + 7L * TrialLogic.MILLIS_PER_DAY)
        assertTrue(day7.isLocked)
        assertEquals(TrialLockReason.TRIAL_EXPIRED, day7.lockReason)
        assertEquals(0, day7.remainingDays)
        assertFalse(day7.showExpiryBanner)
    }

    @Test
    fun clockRollbackBeyondOneHourLocksTrial() {
        val state = PersistedTrialState(
            firstUseAtMillis = baseTime,
            maxSeenAtMillis = baseTime + 2L * TrialLogic.MILLIS_PER_DAY
        )

        // Recul de 30 minutes : toléré
        val withinTolerance = TrialLogic.evaluate(
            state,
            state.maxSeenAtMillis - 30L * TrialLogic.MILLIS_PER_MINUTE
        )
        assertFalse(withinTolerance.isLocked)

        // Recul exact de 1 heure : encore toléré
        val exactHour = TrialLogic.evaluate(
            state,
            state.maxSeenAtMillis - TrialLogic.MILLIS_PER_HOUR
        )
        assertFalse(exactHour.isLocked)

        // Recul de 1h01 : verrouillé
        val rolledBack = TrialLogic.evaluate(
            state,
            state.maxSeenAtMillis - TrialLogic.MILLIS_PER_HOUR - TrialLogic.MILLIS_PER_MINUTE
        )
        assertTrue(rolledBack.isLocked)
        assertEquals(TrialLockReason.CLOCK_ROLLBACK, rolledBack.lockReason)
        assertFalse(rolledBack.showExpiryBanner)
    }

    @Test
    fun mergeStatesSelectsOldestFirstUseAndNewestMaxSeen() {
        val storeA = PersistedTrialState(
            firstUseAtMillis = baseTime + TrialLogic.MILLIS_PER_DAY,
            maxSeenAtMillis = baseTime + 3L * TrialLogic.MILLIS_PER_DAY,
            activated = false,
            failedAttempts = 2,
            lockoutLevel = 0
        )
        val storeB = PersistedTrialState(
            firstUseAtMillis = baseTime,
            maxSeenAtMillis = baseTime + 2L * TrialLogic.MILLIS_PER_DAY,
            activated = false,
            failedAttempts = 1,
            lockoutLevel = 1,
            lockoutUntilMillis = baseTime + 5L * TrialLogic.MILLIS_PER_MINUTE
        )

        val merged = TrialLogic.mergeStates(storeA, storeB)
        assertEquals(baseTime, merged.firstUseAtMillis)
        assertEquals(baseTime + 3L * TrialLogic.MILLIS_PER_DAY, merged.maxSeenAtMillis)
        assertEquals(1, merged.lockoutLevel)
        assertEquals(baseTime + 5L * TrialLogic.MILLIS_PER_MINUTE, merged.lockoutUntilMillis)
    }

    @Test
    fun activatedStateNeverLocksEvenAfterExpiryOrRollback() {
        val activated = PersistedTrialState(
            firstUseAtMillis = baseTime,
            maxSeenAtMillis = baseTime + 30L * TrialLogic.MILLIS_PER_DAY,
            activated = true
        )
        val status = TrialLogic.evaluate(activated, baseTime)
        assertTrue(status.isActivated)
        assertFalse(status.isLocked)
        assertFalse(status.showExpiryBanner)
    }

    @Test
    fun rateLimitingEscalatesFiveFifteenSixtyMinutes() {
        var state = PersistedTrialState(firstUseAtMillis = baseTime, maxSeenAtMillis = baseTime)
        var now = baseTime

        // Première série de 5 échecs -> 5 min
        repeat(4) {
            state = TrialLogic.recordFailedAttempt(state, now)
            assertFalse(TrialLogic.isRateLimited(state, now))
        }
        state = TrialLogic.recordFailedAttempt(state, now)
        assertTrue(TrialLogic.isRateLimited(state, now))
        assertEquals(now + 5L * TrialLogic.MILLIS_PER_MINUTE, state.lockoutUntilMillis)
        assertEquals(1, state.lockoutLevel)

        // Après expiration du 1er blocage, 2e série de 5 échecs -> 15 min
        now = state.lockoutUntilMillis + 1_000L
        repeat(5) {
            state = TrialLogic.recordFailedAttempt(state, now)
        }
        assertEquals(now + 15L * TrialLogic.MILLIS_PER_MINUTE, state.lockoutUntilMillis)
        assertEquals(2, state.lockoutLevel)

        // Après expiration du 2e blocage, 3e série de 5 échecs -> 60 min
        now = state.lockoutUntilMillis + 1_000L
        repeat(5) {
            state = TrialLogic.recordFailedAttempt(state, now)
        }
        assertEquals(now + 60L * TrialLogic.MILLIS_PER_MINUTE, state.lockoutUntilMillis)
        assertEquals(3, state.lockoutLevel)

        // Séries suivantes restent plafonnées à 60 min
        now = state.lockoutUntilMillis + 1_000L
        repeat(5) {
            state = TrialLogic.recordFailedAttempt(state, now)
        }
        assertEquals(now + 60L * TrialLogic.MILLIS_PER_MINUTE, state.lockoutUntilMillis)
        assertEquals(4, state.lockoutLevel)
    }

    @Test
    fun wrongOrMalformedCodesAreRejected() {
        assertFalse(TrialCodeVerifier.verify(""))
        assertFalse(TrialCodeVerifier.verify("   "))
        assertFalse(TrialCodeVerifier.verify("abc123"))
        assertFalse(TrialCodeVerifier.verify("000000"))
        assertFalse(TrialCodeVerifier.verify("123456"))
    }
}
