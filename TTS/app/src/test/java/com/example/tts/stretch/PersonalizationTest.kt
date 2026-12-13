package com.example.tts.stretch

import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.catalog.StretchCatalog
import com.example.tts.stretch.routine.AppStretchConfig
import com.example.tts.stretch.routine.HardPart
import com.example.tts.stretch.routine.PersonalRoutine
import com.example.tts.stretch.routine.RoutineSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek

class PersonalizationTest {

    private val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
    private val neck = catalog.routines.first { it.id == "neck_sitting" }
    private val body = catalog.routines.first { it.id == "full_body_standing" }

    @Test
    fun `chosen intensity applies to every move`() {
        val r = PersonalRoutine.routine(catalog, neck, Category.NECK, Intensity.HIGH, emptySet())
        assertEquals(neck.items.size, r.items.size)
        assertTrue(r.items.all { it.intensity == Intensity.HIGH })
        assertTrue(RoutineSession.steps(catalog, r).all { it.intensity == Intensity.HIGH })
    }

    @Test
    fun `moves using a hard-to-move part are left out`() {
        val r = PersonalRoutine.routine(catalog, body, Category.FULL_BODY, Intensity.MEDIUM, setOf(HardPart.RIGHT_KNEE))
        assertTrue(r.items.isNotEmpty())
        assertTrue(r.items.size < body.items.size)
        r.items.forEach { assertTrue(HardPart.RIGHT_KNEE !in PersonalRoutine.parts(catalog.exercise(it.exerciseId)!!, it.intensity, it.side)) }
    }

    @Test
    fun `working and opposite sides map to right and left parts`() {
        val c02 = catalog.exercise("c02")!!
        val right = PersonalRoutine.parts(c02, Intensity.MEDIUM, Side.RIGHT)
        assertTrue(HardPart.RIGHT_ARM in right)
        assertFalse(HardPart.LEFT_ARM in right)
        assertTrue(HardPart.LEFT_ARM in PersonalRoutine.parts(c02, Intensity.MEDIUM, Side.LEFT))
        // Holding with both hands uses both arms.
        val c01 = PersonalRoutine.parts(catalog.exercise("c01")!!, Intensity.MEDIUM, null)
        assertTrue(HardPart.RIGHT_ARM in c01 && HardPart.LEFT_ARM in c01 && HardPart.NECK in c01)
    }

    @Test
    fun `one side of a one-sided move can stay`() {
        val r = PersonalRoutine.routine(catalog, neck, Category.NECK, Intensity.MEDIUM, setOf(HardPart.LEFT_ARM))
        val c02 = r.items.filter { it.exerciseId == "c02" }
        assertEquals(listOf(Side.RIGHT), c02.map { it.side })
    }

    @Test
    fun `when every move is left out other moves of the category fill in`() {
        val parts = setOf(HardPart.RIGHT_SHOULDER, HardPart.LEFT_SHOULDER)
        val r = PersonalRoutine.routine(catalog, neck, Category.NECK, Intensity.LOW, parts)
        assertTrue(r.items.isNotEmpty())
        assertTrue(r.items.map { it.exerciseId }.toSet().size <= PersonalRoutine.MAX_FALLBACK_MOVES)
        r.items.forEach {
            val e = catalog.exercise(it.exerciseId)!!
            assertTrue(Category.NECK in AppStretchConfig.categories(e))
            assertTrue(e.id !in AppStretchConfig.UNUSED)
            assertTrue(PersonalRoutine.parts(e, it.intensity, it.side).none { p -> p in parts })
        }
    }

    @Test
    fun `nothing left gives an empty routine`() {
        val r = PersonalRoutine.routine(catalog, neck, Category.NECK, Intensity.MEDIUM, setOf(HardPart.NECK, HardPart.RIGHT_SHOULDER, HardPart.LEFT_SHOULDER))
        assertTrue(r.items.isEmpty())
    }

    @Test
    fun `quiet hours within one day`() {
        val w = mapOf(DayOfWeek.MONDAY to listOf(QuietWindow(9 * 60, 12 * 60)))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.MONDAY, 8 * 60 + 59))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.MONDAY, 9 * 60))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.MONDAY, 11 * 60 + 59))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.MONDAY, 12 * 60))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.TUESDAY, 10 * 60))
    }

    @Test
    fun `overnight quiet hours run into the next morning`() {
        val w = mapOf(DayOfWeek.SUNDAY to listOf(QuietWindow(22 * 60, 7 * 60)))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.SUNDAY, 23 * 60))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.SUNDAY, 6 * 60))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.MONDAY, 6 * 60 + 59))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.MONDAY, 7 * 60))
    }

    @Test
    fun `same start and end means all day`() {
        val w = mapOf(DayOfWeek.SATURDAY to listOf(QuietWindow(0, 0)))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.SATURDAY, 0))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.SATURDAY, 23 * 60 + 59))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.SUNDAY, 0))
    }

    @Test
    fun `several ranges in one day`() {
        val w = mapOf(DayOfWeek.WEDNESDAY to listOf(QuietWindow(9 * 60, 10 * 60 + 30), QuietWindow(14 * 60, 15 * 60)))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.WEDNESDAY, 10 * 60))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.WEDNESDAY, 12 * 60))
        assertTrue(QuietHours.isQuiet(w, DayOfWeek.WEDNESDAY, 14 * 60 + 30))
        assertFalse(QuietHours.isQuiet(w, DayOfWeek.WEDNESDAY, 15 * 60))
    }
}
