package com.example.render

import com.example.core.CameraViewPreset
import com.example.core.GeometryMath
import com.example.core.Mat4
import com.example.core.Ray
import com.example.core.Vec2
import com.example.core.Vec3
import kotlin.math.cos
import kotlin.math.sin

data class OrbitCameraState(
    val yawDeg: Float = 36f,
    val pitchDeg: Float = 26f,
    val distance: Float = 5.4f,
    val target: Vec3 = Vec3(0f, 0.8f, 0f),
    val isOrthographic: Boolean = false,
    val fovDeg: Float = 42f,
    val orthoSize: Float = 3.2f,
    val activePreset: CameraViewPreset = CameraViewPreset.PERSPECTIVE
) {
    val eyePosition: Vec3
        get() = GeometryMath.sphericalToCartesian(yawDeg, pitchDeg, distance, target)

    fun viewMatrix(): Mat4 = Mat4.lookAt(eyePosition, target, Vec3.UP)

    fun projectionMatrix(aspect: Float): Mat4 {
        val safeAspect = aspect.coerceAtLeast(0.2f)
        return if (isOrthographic) {
            val h = orthoSize * (distance / 5.4f).coerceIn(0.2f, 8f)
            val w = h * safeAspect
            Mat4.ortho(-w, w, -h, h, 0.05f, 160f)
        } else {
            Mat4.perspective(fovDeg, safeAspect, 0.05f, 160f)
        }
    }

    fun screenPointToRay(screenX: Float, screenY: Float, width: Int, height: Int): Ray {
        if (width <= 0 || height <= 0) return Ray(eyePosition, Vec3(0f, 0f, -1f))
        val ndcX = (2f * screenX) / width - 1f
        val ndcY = 1f - (2f * screenY) / height
        val vp = projectionMatrix(width.toFloat() / height) * viewMatrix()
        val inv = vp.inverted() ?: return Ray(eyePosition, (target - eyePosition).normalized())

        val nearP = inv.transformPoint(Vec3(ndcX, ndcY, -1f))
        val farP = inv.transformPoint(Vec3(ndcX, ndcY, 1f))
        return Ray(nearP, (farP - nearP).normalized())
    }

    fun projectToScreen(worldPoint: Vec3, width: Int, height: Int): Vec2? {
        if (width <= 0 || height <= 0) return null
        val vp = projectionMatrix(width.toFloat() / height) * viewMatrix()
        val d = vp.data
        val cx = d[0] * worldPoint.x + d[4] * worldPoint.y + d[8] * worldPoint.z + d[12]
        val cy = d[1] * worldPoint.x + d[5] * worldPoint.y + d[9] * worldPoint.z + d[13]
        val cw = d[3] * worldPoint.x + d[7] * worldPoint.y + d[11] * worldPoint.z + d[15]
        if (cw <= 0.001f) return null
        val ndcX = cx / cw
        val ndcY = cy / cw
        return Vec2(
            (ndcX * 0.5f + 0.5f) * width,
            (1f - (ndcY * 0.5f + 0.5f)) * height
        )
    }

    fun panByScreenDelta(dx: Float, dy: Float): OrbitCameraState {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val right = Vec3(cos(yawRad).toFloat(), 0f, -sin(yawRad).toFloat())
        val forward = (target - eyePosition).normalized()
        val up = right.cross(forward).normalized()
        val factor = distance * 0.0016f
        return copy(target = target - right * (dx * factor) + up * (dy * factor))
    }

    fun withPreset(preset: CameraViewPreset): OrbitCameraState = when (preset) {
        CameraViewPreset.PERSPECTIVE -> copy(isOrthographic = false, activePreset = preset)
        CameraViewPreset.ORTHOGRAPHIC -> copy(isOrthographic = true, activePreset = preset)
        CameraViewPreset.FRONT -> copy(yawDeg = 0f, pitchDeg = 0f, activePreset = preset)
        CameraViewPreset.BACK -> copy(yawDeg = 180f, pitchDeg = 0f, activePreset = preset)
        CameraViewPreset.RIGHT -> copy(yawDeg = 90f, pitchDeg = 0f, activePreset = preset)
        CameraViewPreset.LEFT -> copy(yawDeg = -90f, pitchDeg = 0f, activePreset = preset)
        CameraViewPreset.TOP -> copy(yawDeg = 0f, pitchDeg = 87f, activePreset = preset)
        CameraViewPreset.BOTTOM -> copy(yawDeg = 0f, pitchDeg = -87f, activePreset = preset)
        CameraViewPreset.SCENE_CAMERA -> copy(isOrthographic = false, activePreset = preset)
    }
}
