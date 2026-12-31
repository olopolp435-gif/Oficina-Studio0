package com.example.animation

import com.example.core.Vec3
import kotlin.math.PI
import kotlin.math.cos

enum class InterpolationType(val label: String) {
    LINEAR("Linear"),
    EASE_IN_OUT("Suave (Ease)"),
    BEZIER("Bezier"),
    STEP("Degrau (Step)")
}

enum class KeyframeProperty(val label: String) {
    POSITION("Posição"),
    ROTATION("Rotação"),
    SCALE("Escala")
}

data class Keyframe(
    val id: String,
    val frame: Int,
    val property: KeyframeProperty,
    val value: Vec3,
    val interpolation: InterpolationType = InterpolationType.EASE_IN_OUT
)

data class ObjectAnimationTrack(
    val objectId: String,
    val keyframes: List<Keyframe> = emptyList()
)

data class AnimationState(
    val currentFrame: Int = 0,
    val startFrame: Int = 0,
    val endFrame: Int = 120,
    val fps: Int = 30,
    val isPlaying: Boolean = false,
    val loop: Boolean = true,
    val tracks: Map<String, ObjectAnimationTrack> = emptyMap()
) {
    fun evaluateVec3(objectId: String, property: KeyframeProperty, frame: Float, fallback: Vec3): Vec3 {
        val kfs = tracks[objectId]?.keyframes
            ?.filter { it.property == property }
            ?.sortedBy { it.frame }
            ?: return fallback
        if (kfs.isEmpty()) return fallback
        if (frame <= kfs.first().frame) return kfs.first().value
        if (frame >= kfs.last().frame) return kfs.last().value

        for (i in 0 until kfs.size - 1) {
            val a = kfs[i]
            val b = kfs[i + 1]
            if (frame >= a.frame && frame <= b.frame) {
                val span = (b.frame - a.frame).coerceAtLeast(1)
                val rawT = ((frame - a.frame) / span).coerceIn(0f, 1f)
                val t = when (a.interpolation) {
                    InterpolationType.LINEAR -> rawT
                    InterpolationType.EASE_IN_OUT -> (0.5f - 0.5f * cos(rawT * PI.toFloat()))
                    InterpolationType.BEZIER -> rawT * rawT * (3f - 2f * rawT)
                    InterpolationType.STEP -> 0f
                }
                return a.value.lerp(b.value, t)
            }
        }
        return fallback
    }

    fun hasKeyframes(objectId: String): Boolean =
        tracks[objectId]?.keyframes?.isNotEmpty() == true
}
