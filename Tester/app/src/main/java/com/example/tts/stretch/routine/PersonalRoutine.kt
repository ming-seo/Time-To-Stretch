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
    NECK, RIGHT_SHOULDER, LEFT_SHOULDER, LOWER_BACK, RIGHT_ARM, LEFT_ARM, HIP, RIGHT_KNEE, LEFT_KNEE
}

/**
 * Builds the routine a session runs from the user's settings: the moves they chose for that stretch (or the basic
 * routine's), every move at the chosen intensity, and each move (each side of a one-sided move) that uses a body part
 * they find hard to move left out and swapped for a similar move they can do. Pure logic.
 */
object PersonalRoutine {

    /**
     * Moves a user can choose for [base]'s stretch: the used moves of [category], plus any of [base]'s own moves that
     * are not in it, in catalog order.
     */
    fun choosable(catalog: StretchCatalog, base: Routine, category: Category): List<Exercise> {
        val inBase = base.items.map { it.exerciseId }.toSet()
        return catalog.exercises.filter {
            it.id !in AppStretchConfig.UNUSED && (category in AppStretchConfig.categories(it) || it.id in inBase)
        }
    }

    /** [base]'s moves, each once, in order: what the routine setting starts from. */
    fun defaultMoves(base: Routine): List<String> = base.items.map { it.exerciseId }.distinct()

    /**
     * The hard-to-move parts doing [exercise] at [intensity] on [side] (null for two-sided moves) uses: what its
     * level involves, with the working / opposite side resolved, plus what it stretches. Arms cover arm, elbow,
     * wrist and hand (holding counts); hips cover hips and glutes. Upper back, chest, sides, thighs, calves and
     * ankles are not offered.
     */
    fun parts(exercise: Exercise, intensity: Intensity, side: Side?): Set<HardPart> {
        val involved = exercise.variant(intensity).involvedWhenDoing(side)
        val targets = exercise.targets.filter { t -> involved.none { it.region == t } }.map { it to SideRef.BOTH }
        return (involved.map { it.region to it.side } + targets).flatMap { (region, s) -> parts(region, s) }.toSet()
    }

    /** Whether [exercise] can be done at all (at least one side) without [hardParts]. */
    fun doable(exercise: Exercise, intensity: Intensity, hardParts: Set<HardPart>): Boolean =
        items(exercise, intensity, hardParts).isNotEmpty()

    private fun parts(region: BodyRegion, side: SideRef): List<HardPart> {
        fun sided(right: HardPart, left: HardPart) = when (side) {
            SideRef.RIGHT -> listOf(right)
            SideRef.LEFT -> listOf(left)
            else -> listOf(right, left)
        }
        return when (region) {
            BodyRegion.NECK -> listOf(HardPart.NECK)
            BodyRegion.SHOULDER -> sided(HardPart.RIGHT_SHOULDER, HardPart.LEFT_SHOULDER)
            BodyRegion.LOWER_BACK -> listOf(HardPart.LOWER_BACK)
            BodyRegion.ELBOW_ARM, BodyRegion.WRIST_HAND -> sided(HardPart.RIGHT_ARM, HardPart.LEFT_ARM)
            BodyRegion.HIP_GLUTE -> listOf(HardPart.HIP)
            BodyRegion.KNEE -> sided(HardPart.RIGHT_KNEE, HardPart.LEFT_KNEE)
            else -> emptyList()
        }
    }

    /** [exercise]'s steps at [intensity] (right then left for one-sided moves) without the sides that use [hardParts]. */
    private fun items(exercise: Exercise, intensity: Intensity, hardParts: Set<HardPart>): List<RoutineItem> =
        (if (exercise.sided) listOf(Side.RIGHT, Side.LEFT) else listOf(null))
            .filter { side -> parts(exercise, intensity, side).none { it in hardParts } }
            // reps null: the app's count for that intensity (AppStretchConfig.reps).
            .map { RoutineItem(exercise.id, intensity, it, null) }

    /**
     * The session routine: [moves] (the user's choice; null = [base]'s moves) at [intensity] without what uses
     * [hardParts]. Each move left out entirely is replaced by the choosable move it shares the most stretched parts
     * with, among those not already in and doable. Empty when nothing can be done.
     */
    fun routine(
        catalog: StretchCatalog,
        base: Routine,
        category: Category,
        intensity: Intensity,
        hardParts: Set<HardPart>,
        moves: List<String>? = null,
    ): Routine {
        val chosen = (moves ?: defaultMoves(base)).mapNotNull { catalog.exercise(it) }
        val used = chosen.map { it.id }.toMutableSet()
        val pool = choosable(catalog, base, category).filter { doable(it, intensity, hardParts) }
        val result = mutableListOf<RoutineItem>()
        for (e in chosen) {
            val kept = items(e, intensity, hardParts)
            if (kept.isNotEmpty()) {
                result += kept
                continue
            }
            val swap = pool.filter { it.id !in used }.maxByOrNull { c -> c.targets.count { it in e.targets } } ?: continue
            used += swap.id
            result += items(swap, intensity, hardParts)
        }
        return base.copy(items = result)
    }
}
