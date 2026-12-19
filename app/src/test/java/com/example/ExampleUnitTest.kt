package com.example

import com.example.data.model.CardValidityStatus
import com.example.data.model.CardValidityUtils
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun computeExpiryDate_studentOneYearAndTeacherTwoYears() {
        assertEquals("18/12/2027", CardValidityUtils.computeExpiryDate("18/12/2026", 1))
        assertEquals("18/12/2028", CardValidityUtils.computeExpiryDate("18/12/2026", 2))
        assertEquals("18/12/2030", CardValidityUtils.computeExpiryDate("18/12/2026", 4))
    }

    @Test
    fun computeExpiryDate_handlesLeapDayCleanly() {
        assertEquals("28/02/2025", CardValidityUtils.computeExpiryDate("29/02/2024", 1))
        assertEquals("29/02/2028", CardValidityUtils.computeExpiryDate("29/02/2024", 4))
    }

    @Test
    fun isValidDateString_enforcesStrictFormat() {
        assertTrue(CardValidityUtils.isValidDateString("18/12/2026"))
        assertFalse(CardValidityUtils.isValidDateString("32/12/2026"))
        assertFalse(CardValidityUtils.isValidDateString("29/02/2025"))
        assertFalse(CardValidityUtils.isValidDateString("2026-12-18"))
        assertFalse(CardValidityUtils.isValidDateString(""))
    }

    @Test
    fun getValidityStatus_classifiesExpiredSoonAndValid() {
        val ref = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(CardValidityStatus.EXPIRED, CardValidityUtils.getValidityStatus("17/12/2026", ref))
        assertEquals(CardValidityStatus.EXPIRING_SOON, CardValidityUtils.getValidityStatus("18/12/2026", ref))
        assertEquals(CardValidityStatus.EXPIRING_SOON, CardValidityUtils.getValidityStatus("16/01/2027", ref))
        assertEquals(CardValidityStatus.VALID, CardValidityUtils.getValidityStatus("17/01/2027", ref))
        assertEquals(CardValidityStatus.UNKNOWN, CardValidityUtils.getValidityStatus("", ref))
    }
}
