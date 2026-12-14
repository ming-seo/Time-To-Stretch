package com.example.tts.stretch.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The stretching exercises and example routines in assets/stretch_catalog.json. */
class StretchCatalog(
    val exercises: List<Exercise>,
    val routines: List<Routine>,
    val sources: Map<String, SourceInfo>,
    val generalCautions: List<Caution>,
    /** Regions allowed to have fewer than three target exercises, with the reason. */
    val coverageExceptions: Map<BodyRegion, String>,
) {
    private val byId = exercises.associateBy { it.id }

    fun exercise(id: String): Exercise? = byId[id]

    /** The NECK or FULL_BODY dataset; an exercise in both categories appears in both. */
    fun forCategory(category: Category): List<Exercise> = exercises.filter { category in it.categories }

    companion object {
        const val ASSET = "stretch_catalog.json"

        fun load(context: Context): StretchCatalog =
            parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })

        fun parse(json: String): StretchCatalog {
            val root = JSONObject(json)
            val sources = root.getJSONObject("sources").let { o ->
                o.keys().asSequence().associateWith { key ->
                    val s = o.getJSONObject(key)
                    SourceInfo(text(s.getJSONObject("org")), s.optStringOrNull("code"), text(s.getJSONObject("title")),
                        s.getString("license"))
                }
            }
            val exceptions = root.getJSONObject("coverageExceptions").let { o ->
                o.keys().asSequence().associate { BodyRegion.valueOf(it) to o.getString(it) }
            }
            return StretchCatalog(
                exercises = root.getJSONArray("exercises").objects().map(::exercise),
                routines = root.getJSONArray("routines").objects().map(::routine),
                sources = sources,
                generalCautions = root.getJSONArray("generalCautions").objects().map(::caution),
                coverageExceptions = exceptions,
            )
        }

        private fun exercise(o: JSONObject): Exercise {
            val notes = o.getJSONObject("categoryNotes")
            val variants = o.getJSONObject("variants")
            return Exercise(
                id = o.getString("id"),
                name = text(o.getJSONObject("name")),
                type = ExerciseType.valueOf(o.getString("type")),
                sided = o.getBoolean("sided"),
                workingSide = o.optJSONObject("workingSide")?.let(::text),
                categories = o.getJSONArray("categories").strings().map(Category::valueOf),
                categoryNotes = notes.keys().asSequence().associate { Category.valueOf(it) to text(notes.getJSONObject(it)) },
                targets = o.getJSONArray("targets").strings().map(BodyRegion::valueOf),
                intensityAxes = o.getJSONArray("intensityAxes").strings().map(IntensityAxis::valueOf),
                intensityAxesNote = text(o.getJSONObject("intensityAxesNote")),
                repsUnit = RepsUnit.valueOf(o.getString("repsUnit")),
                sources = o.getJSONArray("sources").objects().map(::sourceRef),
                cautions = o.getJSONArray("cautions").objects().map(::caution),
                variants = variants.keys().asSequence().associate { Intensity.valueOf(it) to variant(variants.getJSONObject(it)) },
            )
        }

        private fun variant(o: JSONObject) = Variant(
            posture = Posture.valueOf(o.getString("posture")),
            rom = text(o.getJSONObject("rom")),
            holdSec = if (o.isNull("holdSec")) null else o.getInt("holdSec"),
            reps = o.getInt("reps"),
            sets = o.getInt("sets"),
            involved = o.getJSONArray("involved").objects().map {
                InvolvedRegion(BodyRegion.valueOf(it.getString("region")), SideRef.valueOf(it.getString("side")))
            },
            images = o.getJSONArray("images").strings(),
            adjusted = o.getBoolean("adjusted"),
            basis = o.getJSONArray("basis").objects().map(::sourceRef),
        )

        private fun routine(o: JSONObject) = Routine(
            id = o.getString("id"),
            name = text(o.getJSONObject("name")),
            category = o.optStringOrNull("category")?.let(Category::valueOf),
            posture = o.optStringOrNull("posture")?.let(Posture::valueOf),
            items = o.getJSONArray("items").objects().map {
                RoutineItem(it.getString("exerciseId"), Intensity.valueOf(it.getString("intensity")),
                    it.optStringOrNull("side")?.let(Side::valueOf), if (it.isNull("reps")) null else it.getInt("reps"))
            },
        )

        private fun sourceRef(o: JSONObject) =
            SourceRef(o.getString("source"), o.optStringOrNull("item"), o.optStringOrNull("video"), o.optStringOrNull("time"))

        private fun caution(o: JSONObject) = Caution(text(o.getJSONObject("text")), o.getJSONArray("sources").strings())

        private fun text(o: JSONObject) = LocalizedText(o.getString("ko"), o.getString("en"))

        private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

        private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

        private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }
    }
}
