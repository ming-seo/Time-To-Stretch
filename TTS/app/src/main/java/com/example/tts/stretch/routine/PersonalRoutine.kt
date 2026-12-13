package com.example.tts.stretch.routine

import com.example.tts.stretch.catalog.BodyRegion
import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.Exercise
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Routine
import com.example.tts.stretch.catalog.RoutineItem
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.catalog.SideRef
import com.example.tts.stretch.catalog.StretchCatalog

/** Body parts a user can mark as hard to move, as offered in settings (in this order). */
enum class HardPart {
    NECK, RIGHT_SHOULDER, LEFT_SHOULDER, UPPER_BACK, LOWER_BACK, RIGHT_ARM, LEFT_ARM, HIP, RIGHT_KNEE, LEFT_KNEE
}

/**
 * Applies the user's settings to a basic routine: every move at the chosen intensity, and each move (each side of a
 * one-sided move) that uses a body part the user finds hard to move is left out. Pure logic.
 */
object PersonalRoutine {

    /** Most moves to put in when every move of the routine was left out. */
    const val MAX_FALLBACK_MOVES = 3

    /**
     * The hard-to-move parts doing [exercise] at [intensity] on [side] (null for two-sided moves) uses: what its
     * level involves, with the working / opposite side resolved, plus what it stretches. Arms cover arm, elbow,
     * wrist and hand (holding counts); hips cover hips and glutes. Chest, sides, thighs, calves and ankles are not
     * offered.
     */
    fun parts(exercise: Exercise, intensity: Intensity, side: Side?): Set<HardPart> {
        val involved = exercise.variant(intensity).involvedWhenDoing(side)
        val targets = exercise.targets.filter { t -> involved.none { it.region == t } }.map { it to SideRef.BOTH }
        return (involved.map { it.region to it.side } + targets).flatMap { (region, s) -> parts(region, s) }.toSet()
    }

    private fun parts(region: BodyRegion, side: SideRef): List<HardPart> {
        fun sided(right: HardPart, left: HardPart) = when (side) {
            SideRef.RIGHT -> listOf(right)
            SideRef.LEFT -> listOf(left)
            else -> listOf(right, left)
        }
        return when (region) {
            BodyRegion.NECK -> listOf(HardPart.NECK)
            BodyRegion.SHOULDER -> sided(HardPart.RIGHT_SHOULDER, HardPart.LEFT_SHOULDER)
            BodyRegion.UPPER_BACK -> listOf(HardPart.UPPER_BACK)
            BodyRegion.LOWER_BACK -> listOf(HardPart.LOWER_BACK)
            BodyRegion.ELBOW_ARM, BodyRegion.WRIST_HAND -> sided(HardPart.RIGHT_ARM, HardPart.LEFT_ARM)
            BodyRegion.HIP_GLUTE -> listOf(HardPart.HIP)
            BodyRegion.KNEE -> sided(HardPart.RIGHT_KNEE, HardPart.LEFT_KNEE)
            else -> emptyList()
        }
    }

    /**
     * [routine] at [intensity] without the moves (sides) that use any of [hardParts]. When that leaves nothing, up
     * to [MAX_FALLBACK_MOVES] other moves of [category] that avoid them; empty when there are none either.
     */
    fun routine(catalog: StretchCatalog, routine: Routine, category: Category, intensity: Intensity, hardParts: Set<HardPart>): Routine {
        fun avoids(item: RoutineItem) =
            catalog.exercise(item.exerciseId)?.let { parts(it, intensity, item.side).none { p -> p in hardParts } } ?: false
        var items = routine.items.map { it.copy(intensity = intensity) }.filter(::avoids)
        if (items.isEmpty()) {
            items = catalog.exercises
                .filter { it.id !in AppStretchConfig.UNUSED && category in AppStretchConfig.categories(it) }
                .map { e ->
                    val sides = if (e.sided) listOf(Side.RIGHT, Side.LEFT) else listOf(null)
                    sides.map { RoutineItem(e.id, intensity, it, null) }.filter(::avoids)
                }
                .filter { it.isNotEmpty() }
                .take(MAX_FALLBACK_MOVES)
                .flatten()
        }
        return routine.copy(items = items)
    }
}
