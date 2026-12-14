package com.example.tts.stretch.catalog

import android.content.Context
import com.example.tts.AppLanguage

/** Body regions used for both target and involved labels (docs/design/stretch-catalog.md §5.1). */
enum class BodyRegion(val midline: Boolean) {
    NECK(true), SHOULDER(false), CHEST(false), UPPER_BACK(true), SIDE_TRUNK(false), LOWER_BACK(true),
    ELBOW_ARM(false), WRIST_HAND(false), HIP_GLUTE(false), FRONT_THIGH(false), BACK_THIGH(false),
    KNEE(false), CALF_ANKLE(false),
}

/** NECK answers D_n (neck load), FULL_BODY answers D_s (load from not moving). An exercise may be in both. */
enum class Category { NECK, FULL_BODY }

enum class Intensity { LOW, MEDIUM, HIGH }

enum class ExerciseType { STATIC, DYNAMIC }

enum class Posture { SITTING, STANDING, BOTH }

/** What changes between the levels of one exercise. */
enum class IntensityAxis { ROM, HOLD, REPS }

/** What [Variant.reps] counts: per side for one-sided exercises, per direction for circles, or in total. */
enum class RepsUnit { PER_SIDE, PER_DIRECTION, TOTAL }

/**
 * Side of an involved region. One-sided exercises use WORKING / OPPOSITE / MIDLINE, which become LEFT or RIGHT once
 * the side being done is known; two-sided exercises use LEFT / RIGHT / BOTH / MIDLINE.
 */
enum class SideRef { WORKING, OPPOSITE, LEFT, RIGHT, BOTH, MIDLINE }

enum class Side { LEFT, RIGHT }

data class LocalizedText(val ko: String, val en: String) {
    fun get(language: String): String = if (language == "ko") ko else en

    /** Text in the app's chosen language. */
    fun get(context: Context): String = get(AppLanguage.wrap(context).resources.configuration.locales[0].language)
}

data class InvolvedRegion(val region: BodyRegion, val side: SideRef)

/** A source item: [source] is a key of [StretchCatalog.sources]; videos also carry the scene used. */
data class SourceRef(val source: String, val item: String?, val video: String?, val time: String?)

data class Caution(val text: LocalizedText, val sources: List<String>)

data class SourceInfo(val org: LocalizedText, val code: String?, val title: LocalizedText, val license: String)

data class Variant(
    val posture: Posture,
    val rom: LocalizedText,
    /** Null for dynamic exercises. */
    val holdSec: Int?,
    val reps: Int,
    val sets: Int,
    val involved: List<InvolvedRegion>,
    /** Drawable names, drawn for the right side; mirror them for the left. */
    val images: List<String>,
    /** True when no source shows this level and it was set by the ROM rule (doc §5.4). */
    val adjusted: Boolean,
    val basis: List<SourceRef>,
) {
    /** [involved] with WORKING / OPPOSITE turned into the actual side; pass null for two-sided exercises. */
    fun involvedWhenDoing(side: Side?): List<InvolvedRegion> = involved.map {
        when (it.side) {
            SideRef.WORKING -> it.copy(side = if (requireNotNull(side) == Side.LEFT) SideRef.LEFT else SideRef.RIGHT)
            SideRef.OPPOSITE -> it.copy(side = if (requireNotNull(side) == Side.LEFT) SideRef.RIGHT else SideRef.LEFT)
            else -> it
        }
    }
}

data class Exercise(
    val id: String,
    val name: LocalizedText,
    val type: ExerciseType,
    val sided: Boolean,
    /** Which side counts as "working" for one-sided exercises. */
    val workingSide: LocalizedText?,
    val categories: List<Category>,
    val categoryNotes: Map<Category, LocalizedText>,
    /** Regions the exercise stretches, main target first. */
    val targets: List<BodyRegion>,
    val intensityAxes: List<IntensityAxis>,
    val intensityAxesNote: LocalizedText,
    val repsUnit: RepsUnit,
    val sources: List<SourceRef>,
    val cautions: List<Caution>,
    val variants: Map<Intensity, Variant>,
) {
    fun variant(intensity: Intensity): Variant = variants.getValue(intensity)
}

/** One step of a routine. [reps], when set, replaces the variant's reps for this routine (e.g. one hold instead of two). */
data class RoutineItem(val exerciseId: String, val intensity: Intensity, val side: Side?, val reps: Int?)

/** [posture] is the posture the whole routine is done in (null when it does not matter). */
data class Routine(
    val id: String,
    val name: LocalizedText,
    val category: Category?,
    val posture: Posture?,
    val items: List<RoutineItem>,
)
