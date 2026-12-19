package com.example.security

import android.content.Context
import com.example.data.local.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties

sealed class CodeValidationOutcome {
    data object Activated : CodeValidationOutcome()
    data class InvalidCode(val attemptsLeftBeforeLockout: Int) : CodeValidationOutcome()
    data class RateLimited(val lockoutUntilMillis: Long) : CodeValidationOutcome()
}

/**
 * Persiste l'état de la période d'essai dans deux emplacements indépendants :
 * - DataStore (`scolarid_local_prefs`)
 * - fichier interne dans `noBackupFilesDir`
 * Utilise systématiquement la valeur la plus stricte en cas d'écart.
 */
class TrialManager(
    private val context: Context,
    private val sessionManager: SessionManager
) {
    private val mutex = Mutex()
    private val backupStateFile: File
        get() = File(context.noBackupFilesDir, ".scolarid_state")

    private val _status = MutableStateFlow(
        TrialStatus(
            isActivated = false,
            isLocked = false,
            lockReason = TrialLockReason.NONE,
            remainingDays = TrialLogic.TRIAL_DURATION_DAYS,
            showExpiryBanner = false,
            lockoutUntilMillis = 0L,
            failedAttempts = 0
        )
    )
    val status: StateFlow<TrialStatus> = _status.asStateFlow()

    suspend fun refresh(nowMillis: Long = System.currentTimeMillis()): TrialStatus = mutex.withLock {
        val merged = readMergedState()
        val updated = TrialLogic.advanceClock(merged, nowMillis)
        persistBoth(updated)
        val evaluated = TrialLogic.evaluate(updated, nowMillis)
        _status.value = evaluated
        evaluated
    }

    suspend fun submitValidationCode(
        inputCode: String,
        nowMillis: Long = System.currentTimeMillis()
    ): CodeValidationOutcome = mutex.withLock {
        val merged = TrialLogic.advanceClock(readMergedState(), nowMillis)
        if (merged.activated) {
            val evaluated = TrialLogic.evaluate(merged, nowMillis)
            _status.value = evaluated
            return@withLock CodeValidationOutcome.Activated
        }

        if (TrialLogic.isRateLimited(merged, nowMillis)) {
            persistBoth(merged)
            val evaluated = TrialLogic.evaluate(merged, nowMillis)
            _status.value = evaluated
            return@withLock CodeValidationOutcome.RateLimited(merged.lockoutUntilMillis)
        }

        val isValid = withContext(Dispatchers.Default) {
            TrialCodeVerifier.verify(inputCode)
        }

        if (isValid) {
            val activatedState = TrialLogic.recordSuccessfulActivation(merged, nowMillis)
            persistBoth(activatedState)
            val evaluated = TrialLogic.evaluate(activatedState, nowMillis)
            _status.value = evaluated
            CodeValidationOutcome.Activated
        } else {
            val failedState = TrialLogic.recordFailedAttempt(merged, nowMillis)
            persistBoth(failedState)
            val evaluated = TrialLogic.evaluate(failedState, nowMillis)
            _status.value = evaluated
            if (TrialLogic.isRateLimited(failedState, nowMillis)) {
                CodeValidationOutcome.RateLimited(failedState.lockoutUntilMillis)
            } else {
                val left = (TrialLogic.MAX_ATTEMPTS_BEFORE_LOCKOUT - failedState.failedAttempts)
                    .coerceAtLeast(0)
                CodeValidationOutcome.InvalidCode(left)
            }
        }
    }

    private suspend fun readMergedState(): PersistedTrialState {
        val dsState = sessionManager.readTrialState()
        val fileState = readBackupFileState()
        return TrialLogic.mergeStates(dsState, fileState)
    }

    private suspend fun persistBoth(state: PersistedTrialState) {
        sessionManager.writeTrialState(state)
        writeBackupFileState(state)
    }

    private suspend fun readBackupFileState(): PersistedTrialState = withContext(Dispatchers.IO) {
        val file = backupStateFile
        if (!file.exists()) return@withContext PersistedTrialState()
        runCatching {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            PersistedTrialState(
                firstUseAtMillis = props.getProperty(KEY_FIRST_USE)?.toLongOrNull() ?: 0L,
                maxSeenAtMillis = props.getProperty(KEY_MAX_SEEN)?.toLongOrNull() ?: 0L,
                activated = props.getProperty(KEY_ACTIVATED)?.toBooleanStrictOrNull() ?: false,
                failedAttempts = props.getProperty(KEY_FAILED_ATTEMPTS)?.toIntOrNull() ?: 0,
                lockoutLevel = props.getProperty(KEY_LOCKOUT_LEVEL)?.toIntOrNull() ?: 0,
                lockoutUntilMillis = props.getProperty(KEY_LOCKOUT_UNTIL)?.toLongOrNull() ?: 0L
            )
        }.getOrDefault(PersistedTrialState())
    }

    private suspend fun writeBackupFileState(state: PersistedTrialState) = withContext(Dispatchers.IO) {
        runCatching {
            val file = backupStateFile
            file.parentFile?.mkdirs()
            val props = Properties().apply {
                setProperty(KEY_FIRST_USE, state.firstUseAtMillis.toString())
                setProperty(KEY_MAX_SEEN, state.maxSeenAtMillis.toString())
                setProperty(KEY_ACTIVATED, state.activated.toString())
                setProperty(KEY_FAILED_ATTEMPTS, state.failedAttempts.toString())
                setProperty(KEY_LOCKOUT_LEVEL, state.lockoutLevel.toString())
                setProperty(KEY_LOCKOUT_UNTIL, state.lockoutUntilMillis.toString())
            }
            val tmp = File(file.parentFile, ".scolarid_state.tmp")
            tmp.outputStream().use { props.store(it, null) }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private companion object {
        const val KEY_FIRST_USE = "t0"
        const val KEY_MAX_SEEN = "t1"
        const val KEY_ACTIVATED = "a"
        const val KEY_FAILED_ATTEMPTS = "f"
        const val KEY_LOCKOUT_LEVEL = "l"
        const val KEY_LOCKOUT_UNTIL = "u"
    }
}
