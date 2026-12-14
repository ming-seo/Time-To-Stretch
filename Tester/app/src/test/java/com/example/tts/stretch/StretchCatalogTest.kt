package com.example.tts.stretch

import com.example.tts.stretch.catalog.BodyRegion
import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.ExerciseType
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.IntensityAxis
import com.example.tts.stretch.catalog.Posture
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.catalog.SideRef
import com.example.tts.stretch.catalog.StretchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks assets/stretch_catalog.json against the rules in docs/design/stretch-catalog.md. */
class StretchCatalogTest {
    private val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
    private val levels = Intensity.entries

    @Test
    fun parsesAllExercisesWithUniqueIds() {
        assertEquals(31, catalog.exercises.size)
        assertEquals(catalog.exercises.size, catalog.exercises.map { it.id }.toSet().size)
    }

    @Test
    fun everyExerciseHasThreeLevels() {
        for (e in catalog.exercises) assertEquals(e.id, levels.toSet(), e.variants.keys)
    }

    @Test
    fun declaredAxesChangeAndOthersStayFixed() {
        for (e in catalog.exercises) {
            val v = levels.map(e::variant)
            val roms = v.map { it.rom.ko }
            val holds = v.map { it.holdSec }
            val reps = v.map { it.reps }
            if (IntensityAxis.ROM in e.intensityAxes) assertEquals("${e.id} ROM", 3, roms.toSet().size)
            if (IntensityAxis.HOLD in e.intensityAxes) {
                assertTrue("${e.id} hold", holds.zipWithNext().all { (a, b) -> a!! < b!! })
            } else {
                assertEquals("${e.id} hold fixed", 1, holds.toSet().size)
            }
            if (IntensityAxis.REPS in e.intensityAxes) {
                assertTrue("${e.id} reps", reps.zipWithNext().all { (a, b) -> a < b })
            } else {
                assertEquals("${e.id} reps fixed", 1, reps.toSet().size)
            }
            assertEquals("${e.id} sets fixed", 1, v.map { it.sets }.toSet().size)
        }
    }

    @Test
    fun levelsNeverGetEasierFromLowToHigh() {
        for (e in catalog.exercises) {
            val v = levels.map(e::variant)
            assertTrue(e.id, v.zipWithNext().all { (a, b) -> (a.holdSec ?: 0) <= (b.holdSec ?: 0) && a.reps <= b.reps })
        }
    }

    @Test
    fun holdOnlyForStaticExercises() {
        for (e in catalog.exercises) for (v in e.variants.values) {
            assertEquals(e.id, e.type == ExerciseType.STATIC, v.holdSec != null)
        }
    }

    @Test
    fun sideLabelsMatchTheExerciseAndRegion() {
        val oneSided = setOf(SideRef.WORKING, SideRef.OPPOSITE)
        val twoSided = setOf(SideRef.LEFT, SideRef.RIGHT, SideRef.BOTH)
        for (e in catalog.exercises) for (v in e.variants.values) for (r in v.involved) {
            if (r.region.midline) {
                assertEquals("${e.id} ${r.region}", SideRef.MIDLINE, r.side)
            } else {
                assertTrue("${e.id} ${r.region} ${r.side}", r.side in if (e.sided) oneSided else twoSided)
            }
        }
    }

    @Test
    fun workingSideResolvesToTheSideBeingDone() {
        val e = catalog.exercise("c02")!!
        val left = e.variant(Intensity.MEDIUM).involvedWhenDoing(Side.LEFT)
        assertTrue(left.none { it.side == SideRef.WORKING || it.side == SideRef.OPPOSITE })
        assertTrue(left.any { it.region == BodyRegion.WRIST_HAND && it.side == SideRef.LEFT })
    }

    @Test
    fun targetsAreAlwaysInvolved() {
        for (e in catalog.exercises) for (v in e.variants.values) {
            val involved = v.involved.map { it.region }.toSet()
            assertTrue(e.id, involved.containsAll(e.targets))
        }
    }

    @Test
    fun everyImageExists() {
        for (e in catalog.exercises) for (v in e.variants.values) {
            assertEquals(e.id, if (e.type == ExerciseType.STATIC) 1 else 2, v.images.size)
            for (name in v.images) assertTrue(name, File("src/main/res/drawable/$name.xml").isFile)
        }
    }

    @Test
    fun everyExerciseAndLevelIsTracedToASource() {
        for (e in catalog.exercises) {
            assertTrue(e.id, e.sources.isNotEmpty())
            assertTrue(e.id, e.variants.values.any { !it.adjusted })
            for (s in e.sources + e.variants.values.flatMap { it.basis }) assertTrue(s.source, s.source in catalog.sources)
            for (v in e.variants.values) assertEquals(e.id, v.adjusted, v.basis.isEmpty())
        }
    }

    @Test
    fun neckExercisesMainlyTargetNeckRegions() {
        val neckRegions = setOf(BodyRegion.NECK, BodyRegion.SHOULDER, BodyRegion.CHEST, BodyRegion.UPPER_BACK)
        for (e in catalog.exercises) {
            assertEquals(e.id, e.targets.first() in neckRegions, Category.NECK in e.categories)
            assertTrue(e.id, e.categories.isNotEmpty())
            assertEquals(e.id, e.categories.toSet(), e.categoryNotes.keys)
        }
    }

    @Test
    fun categoryDatasetsShareExercisesInBoth() {
        val neck = catalog.forCategory(Category.NECK)
        val full = catalog.forCategory(Category.FULL_BODY)
        assertTrue(neck.intersect(full.toSet()).isNotEmpty())
        assertEquals(catalog.exercises.toSet(), (neck + full).toSet())
    }

    @Test
    fun everyRegionHasThreeTargetExercisesUnlessExcepted() {
        for (region in BodyRegion.entries) {
            val count = catalog.exercises.count { region in it.targets }
            if (region in catalog.coverageExceptions) {
                assertTrue("$region is listed as an exception but has $count", count < 3)
            } else {
                assertTrue("$region has $count", count >= 3)
            }
        }
    }

    @Test
    fun routinesReferenceRealExercisesAndSides() {
        assertTrue(catalog.routines.isNotEmpty())
        for (r in catalog.routines) for (item in r.items) {
            val e = catalog.exercise(item.exerciseId)
            assertTrue("${r.id} ${item.exerciseId}", e != null)
            assertEquals("${r.id} ${item.exerciseId} side", e!!.sided, item.side != null)
            if (r.category != null) assertTrue("${r.id} ${e.id}", r.category in e.categories)
            val v = e.variant(item.intensity)
            if (r.posture != null) assertTrue("${r.id} ${e.id} posture", v.posture == Posture.BOTH || v.posture == r.posture)
            item.reps?.let { assertTrue("${r.id} ${e.id} reps", it in 1..v.reps) }
        }
    }

    @Test
    fun basicRoutinesCoverEachAlertAndPosture() {
        val basics = mapOf(
            "neck_sitting" to (Category.NECK to Posture.SITTING),
            "full_body_sitting" to (Category.FULL_BODY to Posture.SITTING),
            "full_body_standing" to (Category.FULL_BODY to Posture.STANDING),
        )
        for ((id, want) in basics) {
            val r = catalog.routines.single { it.id == id }
            assertEquals(id, want, r.category to r.posture)
        }
    }
}
