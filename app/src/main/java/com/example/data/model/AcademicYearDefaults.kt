package com.example.data.model

import java.util.Calendar

/**
 * Calcule dynamiquement l'année scolaire en cours (ex. 2026-2027)
 * et les préfixes de matricule associés (élèves / enseignants) à partir de la date système.
 */
object AcademicYearDefaults {

    fun currentStartYear(calendar: Calendar = Calendar.getInstance()): Int {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) // 0 = Janvier, 7 = Août
        return if (month >= Calendar.AUGUST) year else year - 1
    }

    fun currentAcademicYear(calendar: Calendar = Calendar.getInstance()): String {
        val startYear = currentStartYear(calendar)
        return "$startYear-${startYear + 1}"
    }

    fun defaultMatriculePrefix(calendar: Calendar = Calendar.getInstance()): String {
        val startYear = currentStartYear(calendar)
        return "EL-$startYear-"
    }

    fun defaultTeacherMatriculePrefix(calendar: Calendar = Calendar.getInstance()): String {
        val startYear = currentStartYear(calendar)
        return "ENS-$startYear-"
    }
}
