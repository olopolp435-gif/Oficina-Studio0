package com.example.core

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class Vec2(val x: Float = 0f, val y: Float = 0f) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    fun length(): Float = sqrt(x * x + y * y)
}

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun times(o: Vec3) = Vec3(x * o.x, y * o.y, z * o.z)
    operator fun div(s: Float) = if (abs(s) > 1e-6f) Vec3(x / s, y / s, z / s) else ZERO
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSq(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSq())
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else UP
    }

    fun distanceTo(o: Vec3): Float = (this - o).length()
    fun lerp(target: Vec3, t: Float): Vec3 = Vec3(
        x + (target.x - x) * t,
        y + (target.y - y) * t,
        z + (target.z - z) * t
    )

    fun toArray(): FloatArray = floatArrayOf(x, y, z)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val ONE = Vec3(1f, 1f, 1f)
        val UP = Vec3(0f, 1f, 0f)
        val RIGHT = Vec3(1f, 0f, 0f)
        val FORWARD = Vec3(0f, 0f, 1f)
    }
}

data class Vec4(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val w: Float = 1f)

/** Unit quaternion matching right-handed Y * X * Z Euler convention (zero gimbal lock). */
data class Quat(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val w: Float = 1f) {
    operator fun times(o: Quat): Quat = Quat(
        x = w * o.x + x * o.w + y * o.z - z * o.y,
        y = w * o.y - x * o.z + y * o.w + z * o.x,
        z = w * o.z + x * o.y - y * o.x + z * o.w,
        w = w * o.w - x * o.x - y * o.y - z * o.z
    )

    fun normalized(): Quat {
        val len = sqrt(x * x + y * y + z * z + w * w)
        return if (len > 1e-6f) Quat(x / len, y / len, z / len, w / len) else IDENTITY
    }

    fun transformVector(v: Vec3): Vec3 {
        val qv = Vec3(x, y, z)
        val t = qv.cross(v) * 2f
        return v + t * w + qv.cross(t)
    }

    fun toMat4(): Mat4 {
        val n = normalized()
        val xx = n.x * n.x; val yy = n.y * n.y; val zz = n.z * n.z
        val xy = n.x * n.y; val xz = n.x * n.z; val yz = n.y * n.z
        val wx = n.w * n.x; val wy = n.w * n.y; val wz = n.w * n.z
        val m = Mat4.identity()
        m.data[0] = 1f - 2f * (yy + zz); m.data[4] = 2f * (xy - wz);      m.data[8] = 2f * (xz + wy)
        m.data[1] = 2f * (xy + wz);      m.data[5] = 1f - 2f * (xx + zz); m.data[9] = 2f * (yz - wx)
        m.data[2] = 2f * (xz - wy);      m.data[6] = 2f * (yz + wx);      m.data[10] = 1f - 2f * (xx + yy)
        return m
    }

    /** Extracts YXZ intrinsic Euler angles in degrees matching Mat4.fromEulerDeg(rx, ry, rz). */
    fun toEulerDeg(): Vec3 = toMat4().toEulerYXZDeg()

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)

        fun fromAxisAngleDeg(axis: Vec3, angleDeg: Float): Quat {
            val n = axis.normalized()
            val half = Math.toRadians(angleDeg.toDouble() * 0.5)
            val s = sin(half).toFloat()
            val c = cos(half).toFloat()
            return Quat(n.x * s, n.y * s, n.z * s, c).normalized()
        }

        fun fromEulerDeg(rx: Float, ry: Float, rz: Float): Quat {
            val qy = fromAxisAngleDeg(Vec3.UP, ry)
            val qx = fromAxisAngleDeg(Vec3.RIGHT, rx)
            val qz = fromAxisAngleDeg(Vec3.FORWARD, rz)
            return (qy * qx * qz).normalized()
        }
    }
}

data class Ray(val origin: Vec3, val direction: Vec3) {
    fun pointAt(t: Float): Vec3 = origin + direction * t
}

data class Transform(
    val position: Vec3 = Vec3.ZERO,
    val rotationDeg: Vec3 = Vec3.ZERO,
    val scale: Vec3 = Vec3.ONE,
    val pivot: Vec3 = Vec3.ZERO
) {
    fun toMatrixArray(): FloatArray = toMatrix().data

    fun toRotationMatrix(): Mat4 =
        Mat4.fromEulerDeg(rotationDeg.x, rotationDeg.y, rotationDeg.z)

    fun toQuaternion(): Quat =
        Quat.fromEulerDeg(rotationDeg.x, rotationDeg.y, rotationDeg.z)

    fun toMatrix(): Mat4 =
        Mat4.translation(position.x, position.y, position.z) *
            Mat4.fromEulerDeg(rotationDeg.x, rotationDeg.y, rotationDeg.z) *
            Mat4.scaling(scale.x, scale.y, scale.z) *
            Mat4.translation(-pivot.x, -pivot.y, -pivot.z)

    /**
     * Rotates cleanly around an arbitrary world-space axis through [worldPivot] using quaternions,
     * compensating [position] so the object spins smoothly in place around the gizmo center
     * without gimbal lock or swinging through the floor.
     */
    fun rotatedAroundWorldPoint(worldPivot: Vec3, worldAxis: Vec3, angleDeg: Float): Transform {
        val qDelta = Quat.fromAxisAngleDeg(worldAxis, angleDeg)
        val qNext = (qDelta * toQuaternion()).normalized()
        val nextEuler = qNext.toEulerDeg()
        // Local point that maps to worldPivot under the current transform:
        val invCur = toMatrix().inverted() ?: return copy(rotationDeg = nextEuler)
        val localPivotPoint = invCur.transformPoint(worldPivot)
        // Compute where localPivotPoint lands if we keep the same position:
        val candidate = copy(rotationDeg = nextEuler)
        val landed = candidate.toMatrix().transformPoint(localPivotPoint)
        val offset = worldPivot - landed
        return candidate.copy(position = position + offset)
    }

    /** Scales cleanly while keeping [worldPivot] anchored in world space. */
    fun scaledAroundWorldPoint(worldPivot: Vec3, nextScale: Vec3): Transform {
        val invCur = toMatrix().inverted() ?: return copy(scale = nextScale)
        val localPivotPoint = invCur.transformPoint(worldPivot)
        val candidate = copy(scale = nextScale)
        val landed = candidate.toMatrix().transformPoint(localPivotPoint)
        return candidate.copy(position = position + (worldPivot - landed))
    }
}

/**
 * 100% Pure Kotlin 4x4 column-major matrix helper (works identically in JVM unit tests and OpenGL ES).
 */
class Mat4(val data: FloatArray = FloatArray(16)) {
    init {
        if (data.all { it == 0f }) setIdentity()
    }

    fun setIdentity() {
        data.fill(0f)
        data[0] = 1f; data[5] = 1f; data[10] = 1f; data[15] = 1f
    }

    fun transformPoint(v: Vec3): Vec3 {
        val x = data[0] * v.x + data[4] * v.y + data[8] * v.z + data[12]
        val y = data[1] * v.x + data[5] * v.y + data[9] * v.z + data[13]
        val z = data[2] * v.x + data[6] * v.y + data[10] * v.z + data[14]
        val w = data[3] * v.x + data[7] * v.y + data[11] * v.z + data[15]
        return if (abs(w) > 1e-6f && abs(w - 1f) > 1e-6f) Vec3(x / w, y / w, z / w) else Vec3(x, y, z)
    }

    fun transformVector(v: Vec3): Vec3 = Vec3(
        data[0] * v.x + data[4] * v.y + data[8] * v.z,
        data[1] * v.x + data[5] * v.y + data[9] * v.z,
        data[2] * v.x + data[6] * v.y + data[10] * v.z
    )

    operator fun times(other: Mat4): Mat4 {
        val a = this.data
        val b = other.data
        val out = FloatArray(16)
        for (col in 0..3) {
            val c4 = col * 4
            for (row in 0..3) {
                out[c4 + row] =
                    a[row] * b[c4] +
                    a[4 + row] * b[c4 + 1] +
                    a[8 + row] * b[c4 + 2] +
                    a[12 + row] * b[c4 + 3]
            }
        }
        return Mat4(out)
    }

    fun inverted(): Mat4? {
        val m = data
        val inv = FloatArray(16)
        inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
        inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
        inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
        inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]
        inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
        inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
        inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
        inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]
        inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
        inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
        inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
        inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]
        inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
        inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
        inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
        inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

        var det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
        if (abs(det) < 1e-10f) return null
        det = 1f / det
        for (i in 0..15) inv[i] *= det
        return Mat4(inv)
    }

    /** Extracts YXZ intrinsic Euler angles (degrees) matching Mat4.fromEulerDeg(rx, ry, rz). */
    fun toEulerYXZDeg(): Vec3 {
        val m = data
        val sx = (-m[9]).coerceIn(-1f, 1f)
        val rx = asin(sx.toDouble())
        val ry: Double
        val rz: Double
        if (abs(sx) < 0.9999f) {
            ry = atan2(m[8].toDouble(), m[10].toDouble())
            rz = atan2(m[1].toDouble(), m[5].toDouble())
        } else {
            ry = atan2((-m[2]).toDouble(), m[0].toDouble())
            rz = 0.0
        }
        return Vec3(
            x = Math.toDegrees(rx).toFloat(),
            y = Math.toDegrees(ry).toFloat(),
            z = Math.toDegrees(rz).toFloat()
        )
    }

    companion object {
        fun identity(): Mat4 = Mat4().also { it.setIdentity() }

        fun translation(x: Float, y: Float, z: Float): Mat4 {
            val m = identity()
            m.data[12] = x; m.data[13] = y; m.data[14] = z
            return m
        }

        fun scaling(x: Float, y: Float, z: Float): Mat4 {
            val m = identity()
            m.data[0] = x; m.data[5] = y; m.data[10] = z
            return m
        }

        fun rotateX(deg: Float): Mat4 {
            val r = Math.toRadians(deg.toDouble())
            val c = cos(r).toFloat(); val s = sin(r).toFloat()
            val m = identity()
            m.data[5] = c; m.data[6] = s
            m.data[9] = -s; m.data[10] = c
            return m
        }

        fun rotateY(deg: Float): Mat4 {
            val r = Math.toRadians(deg.toDouble())
            val c = cos(r).toFloat(); val s = sin(r).toFloat()
            val m = identity()
            m.data[0] = c; m.data[2] = -s
            m.data[8] = s; m.data[10] = c
            return m
        }

        fun rotateZ(deg: Float): Mat4 {
            val r = Math.toRadians(deg.toDouble())
            val c = cos(r).toFloat(); val s = sin(r).toFloat()
            val m = identity()
            m.data[0] = c; m.data[1] = s
            m.data[4] = -s; m.data[5] = c
            return m
        }

        fun fromEulerDeg(rx: Float, ry: Float, rz: Float): Mat4 =
            rotateY(ry) * rotateX(rx) * rotateZ(rz)

        fun lookAt(eye: Vec3, center: Vec3, up: Vec3): Mat4 {
            val f = (center - eye).normalized()
            val s = f.cross(up.normalized()).normalized()
            val u = s.cross(f)
            val m = identity()
            m.data[0] = s.x; m.data[4] = s.y; m.data[8] = s.z; m.data[12] = -s.dot(eye)
            m.data[1] = u.x; m.data[5] = u.y; m.data[9] = u.z; m.data[13] = -u.dot(eye)
            m.data[2] = -f.x; m.data[6] = -f.y; m.data[10] = -f.z; m.data[14] = f.dot(eye)
            return m
        }

        fun perspective(fovYDeg: Float, aspect: Float, near: Float, far: Float): Mat4 {
            val f = 1f / tan(Math.toRadians(fovYDeg.toDouble() * 0.5)).toFloat()
            val rangeRecip = 1f / (near - far)
            val m = FloatArray(16)
            m[0] = f / aspect
            m[5] = f
            m[10] = (far + near) * rangeRecip
            m[11] = -1f
            m[14] = (2f * far * near) * rangeRecip
            return Mat4(m)
        }

        fun ortho(left: Float, right: Float, bottom: Float, top: Float, near: Float, far: Float): Mat4 {
            val rl = 1f / (right - left)
            val tb = 1f / (top - bottom)
            val fn = 1f / (far - near)
            val m = identity()
            m.data[0] = 2f * rl
            m.data[5] = 2f * tb
            m.data[10] = -2f * fn
            m.data[12] = -(right + left) * rl
            m.data[13] = -(top + bottom) * tb
            m.data[14] = -(far + near) * fn
            return m
        }
    }
}

object GeometryMath {
    fun rayTriangleIntersect(ray: Ray, v0: Vec3, v1: Vec3, v2: Vec3): Float? {
        val eps = 1e-6f
        val edge1 = v1 - v0
        val edge2 = v2 - v0
        val h = ray.direction.cross(edge2)
        val a = edge1.dot(h)
        if (a > -eps && a < eps) return null
        val f = 1f / a
        val s = ray.origin - v0
        val u = f * s.dot(h)
        if (u < 0f || u > 1f) return null
        val q = s.cross(edge1)
        val v = f * ray.direction.dot(q)
        if (v < 0f || u + v > 1f) return null
        val t = f * edge2.dot(q)
        return if (t > eps) t else null
    }

    fun rayPlaneIntersect(ray: Ray, planePoint: Vec3, planeNormal: Vec3): Vec3? {
        val denom = ray.direction.dot(planeNormal)
        if (abs(denom) < 1e-5f) return null
        val t = (planePoint - ray.origin).dot(planeNormal) / denom
        return if (t >= 0f) ray.pointAt(t) else null
    }

    fun pointToRayDistance(point: Vec3, ray: Ray): Float {
        val toPoint = point - ray.origin
        val proj = toPoint.dot(ray.direction)
        if (proj < 0f) return Float.MAX_VALUE
        val closest = ray.origin + ray.direction * proj
        return point.distanceTo(closest)
    }

    fun pointToSegmentDistance2D(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return sqrt((px - x1) * (px - x1) + (py - y1) * (py - y1))
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = x1 + t * dx
        val projY = y1 + t * dy
        return sqrt((px - projX) * (px - projX) + (py - projY) * (py - projY))
    }

    fun sphericalToCartesian(yawDeg: Float, pitchDeg: Float, distance: Float, target: Vec3): Vec3 {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble().coerceIn(-88.0, 88.0))
        val x = target.x + (distance * cos(pitch) * sin(yaw)).toFloat()
        val y = target.y + (distance * sin(pitch)).toFloat()
        val z = target.z + (distance * cos(pitch) * cos(yaw)).toFloat()
        return Vec3(x, y, z)
    }
}
