package com.example.tts

import android.content.Context
import com.example.tts.stretch.StretchKind
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.routine.HardPart

/** User-facing names for catalog values. */
object Labels {
    fun part(context: Context, part: HardPart): String = context.getString(
        when (part) {
            HardPart.NECK -> R.string.part_neck
            HardPart.RIGHT_SHOULDER -> R.string.part_right_shoulder
            HardPart.LEFT_SHOULDER -> R.string.part_left_shoulder
            HardPart.UPPER_BACK -> R.string.part_upper_back
            HardPart.LOWER_BACK -> R.string.part_lower_back
            HardPart.RIGHT_ARM -> R.string.part_right_arm
            HardPart.LEFT_ARM -> R.string.part_left_arm
            HardPart.HIP -> R.string.part_hip
            HardPart.RIGHT_KNEE -> R.string.part_right_knee
            HardPart.LEFT_KNEE -> R.string.part_left_knee
        },
    )

    fun intensity(context: Context, intensity: Intensity): String = context.getString(
        when (intensity) {
            Intensity.LOW -> R.string.intensity_low
            Intensity.MEDIUM -> R.string.intensity_medium
            Intensity.HIGH -> R.string.intensity_high
        },
    )

    /** With a short description, for the choice dialog. */
    fun intensityLong(context: Context, intensity: Intensity): String = context.getString(
        when (intensity) {
            Intensity.LOW -> R.string.intensity_low_long
            Intensity.MEDIUM -> R.string.intensity_medium_long
            Intensity.HIGH -> R.string.intensity_high_long
        },
    )

    fun side(context: Context, side: Side): String =
        context.getString(if (side == Side.RIGHT) R.string.side_right else R.string.side_left)

    fun kind(context: Context, kind: StretchKind): String =
        context.getString(if (kind == StretchKind.NECK) R.string.stretch_neck_button else R.string.stretch_body_button)
}
