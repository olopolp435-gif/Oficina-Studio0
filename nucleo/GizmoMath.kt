package com.example.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

enum class GizmoMode { NONE, MOVE, ROTATE, SCALE }

enum class GizmoHandle(val axis: TransformAxis, val mode: GizmoMode) {
    NONE(TransformAxis.NONE, GizmoMode.NONE),
    MOVE_X(TransformAxis.X, GizmoMode.MOVE),
    MOVE_Y(TransformAxis.Y, GizmoMode.MOVE),
    MOVE_Z(TransformAxis.Z, GizmoMode.MOVE),
    ROTATE_X(TransformAxis.X, GizmoMode.ROTATE),
    ROTATE_Y(TransformAxis.Y, GizmoMode.ROTATE),
    ROTATE_Z(TransformAxis.Z, GizmoMode.ROTATE),
    SCALE_X(TransformAxis.X, GizmoMode.SCALE),
    SCALE_Y(TransformAxis.Y, GizmoMode.SCALE),
    SCALE_Z(TransformAxis.Z, GizmoMode.SCALE)
}

/** Shared constants & pure Kotlin hit-testing math so GL rendering and touch picking stay 100% in sync. */
object GizmoMath {
    const val SCALE_DISTANCE_FACTOR = 0.22f
    const val SCALE_MIN = 0.48f
    const val SCALE_MAX = 3.5f
    const val ARROW_SHAFT_LENGTH = 1.05f
    const val ARROW_CONE_TIP = 1.32f
    const val SCALE_BOX_OFFSET = 1.12f
    const val RING_RADIUS = 0.98f
    const val RING_SEGMENTS = 48

    fun computeGizmoScale(eyeDistance: Float): Float =
        (eyeDistance * SCALE_DISTANCE_FACTOR).coerceIn(SCALE_MIN, SCALE_MAX)

    /** Returns the three orthonormal gizmo basis vectors (X, Y, Z) in world space. */
    fun computeBasis(
        orientation: TransformOrientation,
        objectRotation: Mat4,
        selectedFaceNormalLocal: Vec3? = null
    ): Triple<Vec3, Vec3, Vec3> {
        return when (orientation) {
            TransformOrientation.GLOBAL -> Triple(Vec3.RIGHT, Vec3.UP, Vec3.FORWARD)
            TransformOrientation.LOCAL -> Triple(
                objectRotation.transformVector(Vec3.RIGHT).normalized(),
                objectRotation.transformVector(Vec3.UP).normalized(),
                objectRotation.transformVector(Vec3.FORWARD).normalized()
            )
            TransformOrientation.NORMAL -> {
                if (selectedFaceNormalLocal != null && selectedFaceNormalLocal.lengthSq() > 1e-6f) {
                    val z = objectRotation.transformVector(selectedFaceNormalLocal).normalized()
                    val ref = if (abs(z.y) < 0.92f) Vec3.UP else Vec3.RIGHT
                    val x = ref.cross(z).normalized()
                    val y = z.cross(x).normalized()
                    Triple(x, y, z)
                } else {
                    Triple(
                        objectRotation.transformVector(Vec3.RIGHT).normalized(),
                        objectRotation.transformVector(Vec3.UP).normalized(),
                        objectRotation.transformVector(Vec3.FORWARD).normalized()
                    )
                }
            }
        }
    }

    /** Builds a pure rotation Mat4 whose columns are the given orthonormal basis vectors. */
    fun basisToMatrix(axisX: Vec3, axisY: Vec3, axisZ: Vec3): Mat4 {
        val m = Mat4.identity()
        m.data[0] = axisX.x; m.data[1] = axisX.y; m.data[2] = axisX.z
        m.data[4] = axisY.x; m.data[5] = axisY.y; m.data[6] = axisY.z
        m.data[8] = axisZ.x; m.data[9] = axisZ.y; m.data[10] = axisZ.z
        return m
    }

    /** Computes the 3D ring circle points for axisIndex (0=X, 1=Y, 2=Z) in local gizmo space. */
    fun ringPoints(axisIndex: Int, radius: Float = RING_RADIUS, segments: Int = RING_SEGMENTS): List<Vec3> =
        List(segments) { i ->
            val a = 2.0 * PI * i / segments
            val c = cos(a).toFloat() * radius
            val s = sin(a).toFloat() * radius
            when (axisIndex) {
                0 -> Vec3(0f, c, s)
                1 -> Vec3(c, 0f, s)
                else -> Vec3(c, s, 0f)
            }
        }

    /** Computes exact signed screen-space rotation angle delta when dragging along a rotation ring. */
    fun computeScreenRotationDeg(
        touchX: Float,
        touchY: Float,
        dx: Float,
        dy: Float,
        pivotScreen: Vec2,
        axisWorld: Vec3,
        eyePos: Vec3,
        pivotWorld: Vec3,
        project: (Vec3) -> Vec2?,
        sensitivity: Float = 0.72f
    ): Float {
        // Primary method: tangent vector along the projected rotation plane at the current screen point.
        val rx = touchX - pivotScreen.x
        val ry = touchY - pivotScreen.y
        val rLen = hypot(rx, ry)
        if (rLen > 12f) {
            // Check whether the axis points toward or away from the camera so CW/CCW matches the screen ring.
            val toCam = (eyePos - pivotWorld).normalized()
            val facing = axisWorld.dot(toCam)
            val sign = if (facing >= 0f) -1f else 1f
            // Screen Y points down, so screen-space tangent for +CCW around camera-facing axis is (-ry, rx) * sign.
            val tx = -ry / rLen * sign
            val ty = rx / rLen * sign
            val tangentDot = dx * tx + dy * ty
            // Also blend a slight perpendicular fallback when looking almost edge-on at a ring.
            if (abs(facing) > 0.22f) {
                return tangentDot * sensitivity * (58f / rLen.coerceIn(36f, 130f))
            }
        }
        // Edge-on fallback: project the tangent perpendicular to camera view direction and axisWorld.
        val toCam = (eyePos - pivotWorld).normalized()
        val perp = axisWorld.cross(toCam)
        if (perp.lengthSq() > 1e-5f) {
            val p1 = project(pivotWorld + perp.normalized())
            if (p1 != null) {
                val sx = p1.x - pivotScreen.x
                val sy = p1.y - pivotScreen.y
                val sLen = sqrt(sx * sx + sy * sy).coerceAtLeast(1f)
                return ((dx * sx + dy * sy) / sLen) * sensitivity
            }
        }
        return (dx - dy) * 0.45f
    }

    /** Exact hit-test against the actual projected arrows, scale handles, and 3D rotation rings. */
    fun hitTestHandle(
        sx: Float,
        sy: Float,
        center: Vec3,
        scale: Float,
        basis: Triple<Vec3, Vec3, Vec3>,
        showMove: Boolean,
        showRotate: Boolean,
        showScale: Boolean,
        arrowThresholdPx: Float,
        ringThresholdPx: Float,
        project: (Vec3) -> Vec2?
    ): GizmoHandle {
        val pO = project(center) ?: return GizmoHandle.NONE
        val (axX, axY, axZ) = basis
        val axisList = listOf(
            Triple(0, TransformAxis.X, axX),
            Triple(1, TransformAxis.Y, axY),
            Triple(2, TransformAxis.Z, axZ)
        )

        var bestHandle = GizmoHandle.NONE
        var bestDist = Float.MAX_VALUE

        // 1. Scale tip boxes (highest priority in combined mode so user can grab tips reliably)
        if (showScale) {
            val tipThreshold = arrowThresholdPx * 0.95f
            for ((_, axis, dir) in axisList) {
                val tipWorld = center + dir * (scale * SCALE_BOX_OFFSET)
                val pTip = project(tipWorld) ?: continue
                val d = if (showMove) {
                    // In combined mode only the cube tip triggers scale, while shaft triggers move.
                    hypot(sx - pTip.x, sy - pTip.y)
                } else {
                    GeometryMath.pointToSegmentDistance2D(sx, sy, pO.x, pO.y, pTip.x, pTip.y)
                }
                if (d < tipThreshold && d < bestDist) {
                    bestDist = d
                    bestHandle = when (axis) {
                        TransformAxis.X -> GizmoHandle.SCALE_X
                        TransformAxis.Y -> GizmoHandle.SCALE_Y
                        else -> GizmoHandle.SCALE_Z
                    }
                }
            }
        }

        // 2. Move arrow shafts + cones
        if (showMove) {
            for ((_, axis, dir) in axisList) {
                val endWorld = center + dir * (scale * ARROW_CONE_TIP)
                val pEnd = project(endWorld) ?: continue
                // Skip very center so tapping the pivot dot doesn't snatch an arbitrary axis
                val d = GeometryMath.pointToSegmentDistance2D(sx, sy, pO.x, pO.y, pEnd.x, pEnd.y)
                val distFromOrigin = hypot(sx - pO.x, sy - pO.y)
                if (distFromOrigin >= 8f && d < arrowThresholdPx && d < bestDist) {
                    bestDist = d
                    bestHandle = when (axis) {
                        TransformAxis.X -> GizmoHandle.MOVE_X
                        TransformAxis.Y -> GizmoHandle.MOVE_Y
                        else -> GizmoHandle.MOVE_Z
                    }
                }
            }
        }

        // 3. Rotation rings (sample actual projected 3D ring segments!)
        if (showRotate) {
            val rotMat = basisToMatrix(axX, axY, axZ)
            val segs = 36
            val ringRadius = if (showMove || showScale) RING_RADIUS * 1.18f else RING_RADIUS
            for ((idx, axis, _) in axisList) {
                var prev = project(center + rotMat.transformVector(ringPoint(idx, ringRadius, 0, segs)) * scale)
                var minRingDist = Float.MAX_VALUE
                for (s in 1..segs) {
                    val cur = project(center + rotMat.transformVector(ringPoint(idx, ringRadius, s % segs, segs)) * scale)
                    if (prev != null && cur != null) {
                        val d = GeometryMath.pointToSegmentDistance2D(sx, sy, prev.x, prev.y, cur.x, cur.y)
                        if (d < minRingDist) minRingDist = d
                    }
                    prev = cur
                }
                if (minRingDist < ringThresholdPx && minRingDist < bestDist) {
                    bestDist = minRingDist
                    bestHandle = when (axis) {
                        TransformAxis.X -> GizmoHandle.ROTATE_X
                        TransformAxis.Y -> GizmoHandle.ROTATE_Y
                        else -> GizmoHandle.ROTATE_Z
                    }
                }
            }
        }

        return bestHandle
    }

    private fun ringPoint(axisIndex: Int, radius: Float, i: Int, segs: Int): Vec3 {
        val a = 2.0 * PI * i / segs
        val c = cos(a).toFloat() * radius
        val s = sin(a).toFloat() * radius
        return when (axisIndex) {
            0 -> Vec3(0f, c, s)
            1 -> Vec3(c, 0f, s)
            else -> Vec3(c, s, 0f)
        }
    }
}
