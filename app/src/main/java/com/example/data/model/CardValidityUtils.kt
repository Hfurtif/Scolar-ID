package com.example.data.model

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class CardValidityStatus {
    VALID,
    EXPIRING_SOON,
    EXPIRED,
    UNKNOWN
}

object CardValidityUtils {
    const val DEFAULT_STUDENT_VALIDITY_YEARS = 1
    const val DEFAULT_TEACHER_VALIDITY_YEARS = 2
    const val MIN_VALIDITY_YEARS = 1
    const val MAX_VALIDITY_YEARS = 20
    const val EXPIRING_SOON_DAYS = 30L
    const val DATE_PATTERN = "dd/MM/yyyy"

    private const val MILLIS_PER_DAY = 86_400_000L

    private fun newFormatter(): SimpleDateFormat =
        SimpleDateFormat(DATE_PATTERN, Locale.ROOT).apply { isLenient = false }

    fun clampValidityYears(years: Int, fallback: Int): Int {
        val candidate = if (years <= 0) fallback else years
        return candidate.coerceIn(MIN_VALIDITY_YEARS, MAX_VALIDITY_YEARS)
    }

    fun formatDate(epochMillis: Long): String {
        val safeMillis = if (epochMillis > 0L) epochMillis else System.currentTimeMillis()
        return newFormatter().format(Date(safeMillis))
    }

    fun todayFormatted(nowCalendar: Calendar = Calendar.getInstance()): String =
        newFormatter().format(nowCalendar.time)

    fun normalizeToMidnight(calendar: Calendar): Calendar =
        (calendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    fun parseDate(raw: String): Calendar? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val pos = ParsePosition(0)
        val parsed = newFormatter().parse(trimmed, pos) ?: return null
        if (pos.index != trimmed.length) return null
        return Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun isValidDateString(raw: String): Boolean = parseDate(raw) != null

    fun parseDateToMillis(raw: String): Long? = parseDate(raw)?.timeInMillis

    fun computeExpiryDate(issueDate: String, validityYears: Int): String {
        val safeYears = validityYears.coerceIn(MIN_VALIDITY_YEARS, MAX_VALIDITY_YEARS)
        val base = parseDate(issueDate) ?: normalizeToMidnight(Calendar.getInstance())
        val expiry = (base.clone() as Calendar).apply {
            add(Calendar.YEAR, safeYears)
        }
        return newFormatter().format(expiry.time)
    }

    fun defaultIssueAndExpiry(
        createdAtMillis: Long,
        validityYears: Int,
        fallbackNowMillis: Long = System.currentTimeMillis()
    ): Pair<String, String> {
        val baseMillis = if (createdAtMillis > 0L) createdAtMillis else fallbackNowMillis
        val issue = formatDate(baseMillis)
        val expiry = computeExpiryDate(issue, validityYears)
        return issue to expiry
    }

    fun resolveDates(
        issueDate: String,
        expiryDate: String,
        createdAtMillis: Long,
        validityYears: Int,
        fallbackNowMillis: Long = System.currentTimeMillis()
    ): Pair<String, String> {
        val safeYears = validityYears.coerceIn(MIN_VALIDITY_YEARS, MAX_VALIDITY_YEARS)
        val resolvedIssue = if (isValidDateString(issueDate)) {
            issueDate.trim()
        } else {
            formatDate(if (createdAtMillis > 0L) createdAtMillis else fallbackNowMillis)
        }
        val resolvedExpiry = if (isValidDateString(expiryDate)) {
            expiryDate.trim()
        } else {
            computeExpiryDate(resolvedIssue, safeYears)
        }
        return resolvedIssue to resolvedExpiry
    }

    fun daysUntilExpiry(
        expiryDate: String,
        nowCalendar: Calendar = Calendar.getInstance()
    ): Long? {
        val expiryCal = parseDate(expiryDate) ?: return null
        val todayCal = normalizeToMidnight(nowCalendar)
        // Use UTC-adjusted day difference to avoid DST off-by-one shifts.
        val todayUtc = todayCal.timeInMillis + todayCal.timeZone.getOffset(todayCal.timeInMillis)
        val expiryUtc = expiryCal.timeInMillis + expiryCal.timeZone.getOffset(expiryCal.timeInMillis)
        return (expiryUtc - todayUtc) / MILLIS_PER_DAY
    }

    fun getValidityStatus(
        expiryDate: String,
        nowCalendar: Calendar = Calendar.getInstance()
    ): CardValidityStatus {
        val days = daysUntilExpiry(expiryDate, nowCalendar) ?: return CardValidityStatus.UNKNOWN
        return when {
            days < 0L -> CardValidityStatus.EXPIRED
            days < EXPIRING_SOON_DAYS -> CardValidityStatus.EXPIRING_SOON
            else -> CardValidityStatus.VALID
        }
    }
}
