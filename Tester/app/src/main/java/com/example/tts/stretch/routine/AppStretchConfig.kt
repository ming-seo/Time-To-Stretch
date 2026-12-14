package com.example.tts.stretch.routine

import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.Exercise
import com.example.tts.stretch.catalog.Intensity

/**
 * What the app does differently from the stretch catalog (assets/stretch_catalog.json), decided by the team from
 * on-device testing (move sheet, 2026-12-13). The catalog keeps its sourced values and design rules; the app reads
 * these on top of it.
 */
object AppStretchConfig {
    /** Moves the app leaves out: dropped by the team, hand-only moves the pose detector can't see, or not checkable. */
    val UNUSED = setOf("c03", "c12", "c13", "c15", "c16", "c10", "c17", "c18", "c19", "c20")

    /**
     * Moves whose on-screen "right"/"left" is the catalog's other side. The catalog names c21 by the stretched side
     * (raise the right arm, bend left) and c22 by the side turned toward; in testing these read the other way round,
     * so the app shows and judges the catalog's other side under each label.
     */
    val SIDE_SWAPPED = setOf("c21", "c22")

    /** Which alert each move answers in the app: NECK for D_n, FULL_BODY for D_s (some both). */
    private val CATEGORIES = mapOf(
        "c01" to setOf(Category.NECK),
        "c02" to setOf(Category.NECK),
        "c04" to setOf(Category.NECK),
        "c05" to setOf(Category.NECK),
        "c06" to setOf(Category.NECK),
        "c07" to setOf(Category.FULL_BODY),
        "c08" to setOf(Category.FULL_BODY),
        "c09" to setOf(Category.NECK, Category.FULL_BODY),
        "c11" to setOf(Category.FULL_BODY),
        "c14" to setOf(Category.NECK, Category.FULL_BODY),
    )

    fun categories(exercise: Exercise): Set<Category> = CATEGORIES[exercise.id] ?: exercise.categories.toSet()

    /** Every hold is done once (short breaks, not a workout). */
    const val STATIC_REPS = 1

    /** Repetitions of dynamic moves by intensity (LOW, MEDIUM, HIGH), per direction for circling moves. */
    private val DYNAMIC_REPS = mapOf(
        "c05" to intArrayOf(5, 5, 7),
        "c06" to intArrayOf(5, 5, 7),
        "c07" to intArrayOf(5, 5, 7),
        "c24" to intArrayOf(5, 5, 7),
        "c37" to intArrayOf(5, 5, 7),
    )

    /** Holds (static) or repetitions (dynamic) the app asks for; falls back to the catalog for a move not listed. */
    fun reps(exercise: Exercise, intensity: Intensity, catalogReps: Int, static: Boolean): Int =
        if (static) STATIC_REPS else DYNAMIC_REPS[exercise.id]?.get(intensity.ordinal) ?: catalogReps
}
