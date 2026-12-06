package com.example.tracker.ui.workout

import com.example.tracker.domain.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetInputTest {

    @Test
    fun parseWeight_acceptsDotOrCommaAndRejectsInvalid() {
        assertEquals(47.5, SetInput.parseWeight("47.5")!!, 0.0)
        assertEquals(47.5, SetInput.parseWeight(" 47,5 ")!!, 0.0)
        assertEquals(0.0, SetInput.parseWeight("0")!!, 0.0)
        assertNull(SetInput.parseWeight(""))
        assertNull(SetInput.parseWeight("-5"))
        assertNull(SetInput.parseWeight("abc"))
        assertNull(SetInput.parseWeight("5000"))
    }

    @Test
    fun parseReps_requiresAtLeastOne() {
        assertEquals(8, SetInput.parseReps("8"))
        assertNull(SetInput.parseReps("0"))
        assertNull(SetInput.parseReps("8.5"))
        assertNull(SetInput.parseReps(""))
    }

    @Test
    fun formatWeight_dropsTrailingZeros() {
        assertEquals("50", SetInput.formatWeight(50.0))
        assertEquals("47.5", SetInput.formatWeight(47.5))
        assertEquals("", SetInput.formatWeight(null))
    }

    @Test
    fun stepWeight_movesByTwoAndAHalfKgAndStopsAtZero() {
        assertEquals("50", SetInput.stepWeight("47.5", 1))
        assertEquals("45", SetInput.stepWeight("47,5", -1))
        assertEquals("2.5", SetInput.stepWeight("", 1))
        assertEquals("0", SetInput.stepWeight("1", -1))
    }

    @Test
    fun stepReps_movesByOneAndStopsAtOne() {
        assertEquals("9", SetInput.stepReps("8", 1))
        assertEquals("1", SetInput.stepReps("1", -1))
        assertEquals("1", SetInput.stepReps("", 1))
    }

    @Test
    fun pounds_areTypedInPoundsAndSavedInKg() {
        val kg = SetInput.parseWeight("225", WeightUnit.LB)!!
        assertEquals(102.058, kg, 0.001)
        // Back to the same text, not 224.99.
        assertEquals("225", SetInput.formatWeight(kg, WeightUnit.LB))
        assertEquals("230", SetInput.stepWeight("225", 1, WeightUnit.LB))
        assertEquals("5", SetInput.stepWeight("", 1, WeightUnit.LB))
        // 1,000 kg is the cap in either unit.
        assertNull(SetInput.parseWeight("2300", WeightUnit.LB))
    }

    @Test
    fun arabicDigits_areRead() {
        assertEquals(47.5, SetInput.parseWeight("٤٧٫٥")!!, 0.0)
        assertEquals(8, SetInput.parseReps("٨"))
        assertEquals("9", SetInput.stepReps("٨", 1))
    }
}
