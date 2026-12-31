package com.example.geometry

import kotlin.math.hypot
import com.example.core.Vec2
import com.example.core.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class PrimitiveType(val label: String, val supportsSegments: Boolean = true, val supportsSubdivisions: Boolean = false) {
    CUBE("Cubo", supportsSegments = false, supportsSubdivisions = true),
    SPHERE("Esfera", supportsSegments = true, supportsSubdivisions = false),
    UV_SPHERE("Esfera UV", supportsSegments = true, supportsSubdivisions = false),
    ICOSPHERE("Icosfera", supportsSegments = false, supportsSubdivisions = true),
    CYLINDER("Cilindro", supportsSegments = true, supportsSubdivisions = false),
    CONE("Cone", supportsSegments = true, supportsSubdivisions = false),
    PLANE("Plano", supportsSegments = true, supportsSubdivisions = false),
    TORUS("Toro", supportsSegments = true, supportsSubdivisions = false),
    CIRCLE("Círculo", supportsSegments = true, supportsSubdivisions = false),
    PYRAMID("Pirâmide", supportsSegments = false, supportsSubdivisions = false),
    CLAY_BALL("Massinha", supportsSegments = false),
    ROCK("Pedra", supportsSegments = false),
    GROUND("Chão", supportsSegments = false),
    TOP_HAT("Cartola", supportsSegments = false)
}

data class PrimitiveParams(
    val size: Float = 1.6f,
    val segments: Int = 16,
    val rings: Int = 12,
    val subdivisions: Int = 1
)

object Primitives {

    fun create(type: PrimitiveType, params: PrimitiveParams = PrimitiveParams()): EditableMesh = when (type) {
        PrimitiveType.CUBE -> createCube(params.size, params.subdivisions)
        PrimitiveType.SPHERE -> createUvSphere(params.size * 0.55f, params.segments.coerceIn(8, 48), params.rings.coerceIn(6, 32))
        PrimitiveType.UV_SPHERE -> createUvSphere(params.size * 0.55f, params.segments.coerceIn(8, 48), params.rings.coerceIn(6, 32))
        PrimitiveType.ICOSPHERE -> createIcosphere(params.size * 0.55f, params.subdivisions.coerceIn(0, 3))
        PrimitiveType.CYLINDER -> createCylinder(params.size * 0.45f, params.size * 0.95f, params.segments.coerceIn(6, 48))
        PrimitiveType.CONE -> createCone(params.size * 0.5f, params.size, params.segments.coerceIn(6, 48))
        PrimitiveType.PLANE -> createPlane(params.size * 1.4f, params.segments.coerceIn(1, 24))
        PrimitiveType.TORUS -> createTorus(params.size * 0.45f, params.size * 0.18f, params.segments.coerceIn(8, 48), params.rings.coerceIn(6, 32))
        PrimitiveType.CIRCLE -> createCircle(params.size * 0.55f, params.segments.coerceIn(6, 48))
        PrimitiveType.PYRAMID -> createPyramid(params.size * 0.85f, params.size)
        PrimitiveType.CLAY_BALL -> createCubeSphere(32, params.size * 0.55f) { it }
        PrimitiveType.ROCK -> createRock(params.size * 0.55f)
        PrimitiveType.GROUND -> createGround(params.size * 2.5f)
        PrimitiveType.TOP_HAT -> createTopHat(params.size * 0.6f)
    }

    /** Evenly spaced quad sphere (no pinched poles), deformed by [shape] and resting on the floor. */
    private fun createCubeSphere(n: Int, radius: Float, smooth: Boolean = true, shape: (Vec3) -> Vec3): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val index = HashMap<Triple<Int, Int, Int>, Int>()
        fun vertex(x: Int, y: Int, z: Int): Int = index.getOrPut(Triple(x, y, z)) {
            val d = Vec3(2f * x / n - 1f, 2f * y / n - 1f, 2f * z / n - 1f).normalized()
            verts.add(shape(d) * radius)
            verts.lastIndex
        }
        // origin, u and v of each cube side, with u x v pointing outward
        val sides = listOf(
            intArrayOf(0, 0, n, 1, 0, 0, 0, 1, 0), intArrayOf(n, 0, 0, -1, 0, 0, 0, 1, 0),
            intArrayOf(n, 0, n, 0, 0, -1, 0, 1, 0), intArrayOf(0, 0, 0, 0, 0, 1, 0, 1, 0),
            intArrayOf(0, n, n, 1, 0, 0, 0, 0, -1), intArrayOf(0, 0, 0, 1, 0, 0, 0, 0, 1)
        )
        val faces = mutableListOf<MeshFace>()
        for (s in sides) {
            fun at(i: Int, j: Int) = vertex(s[0] + s[3] * i + s[6] * j, s[1] + s[4] * i + s[7] * j, s[2] + s[5] * i + s[8] * j)
            for (i in 0 until n) for (j in 0 until n) {
                faces.add(MeshFace(listOf(at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1))))
            }
        }
        val floor = verts.minOf { it.y }
        return EditableMesh(vertices = verts.map { Vec3(it.x, it.y - floor, it.z) }, faces = faces, smoothShading = smooth)
    }

    fun createCube(size: Float = 1.6f, subdivisions: Int = 0): EditableMesh {
        val h = size * 0.5f
        val verts = listOf(
            Vec3(-h, 0f, h), Vec3(h, 0f, h), Vec3(h, size, h), Vec3(-h, size, h),
            Vec3(-h, 0f, -h), Vec3(h, 0f, -h), Vec3(h, size, -h), Vec3(-h, size, -h)
        )
        val quadUv = listOf(Vec2(0f, 0f), Vec2(1f, 0f), Vec2(1f, 1f), Vec2(0f, 1f))
        val faces = listOf(
            MeshFace(listOf(0, 1, 2, 3), quadUv), // Front
            MeshFace(listOf(5, 4, 7, 6), quadUv), // Back
            MeshFace(listOf(4, 0, 3, 7), quadUv), // Left
            MeshFace(listOf(1, 5, 6, 2), quadUv), // Right
            MeshFace(listOf(3, 2, 6, 7), quadUv), // Top
            MeshFace(listOf(4, 5, 1, 0), quadUv)  // Bottom
        )
        var mesh = EditableMesh(vertices = verts, faces = faces, smoothShading = false)
        // Only apply subdivision when > 1 is explicitly requested so default Cube has 8 crisp vertices
        if (subdivisions > 1) {
            repeat((subdivisions - 1).coerceAtMost(3)) {
                mesh = com.example.modeling.ModelingOps.subdivideAll(mesh)
            }
        }
        return mesh
    }

    fun createUvSphere(radius: Float = 0.9f, segments: Int = 20, rings: Int = 14): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        val cy = radius

        for (r in 0..rings) {
            val phi = PI * r.toDouble() / rings
            val sinP = sin(phi).toFloat()
            val cosP = cos(phi).toFloat()
            for (s in 0..segments) {
                val theta = 2.0 * PI * s.toDouble() / segments
                val x = radius * sinP * cos(theta).toFloat()
                val y = cy + radius * cosP
                val z = radius * sinP * sin(theta).toFloat()
                verts.add(Vec3(x, y, z))
            }
        }
        val row = segments + 1
        for (r in 0 until rings) {
            for (s in 0 until segments) {
                val a = r * row + s
                val b = a + row
                val c = b + 1
                val d = a + 1
                val u0 = s.toFloat() / segments
                val u1 = (s + 1).toFloat() / segments
                val v0 = r.toFloat() / rings
                val v1 = (r + 1).toFloat() / rings
                faces.add(
                    MeshFace(
                        listOf(a, d, c, b),
                        listOf(Vec2(u0, v0), Vec2(u1, v0), Vec2(u1, v1), Vec2(u0, v1))
                    )
                )
            }
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = true)
    }

    fun createIcosphere(radius: Float = 0.9f, subdivisions: Int = 2): EditableMesh {
        val t = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val raw = mutableListOf(
            Vec3(-1f, t, 0f), Vec3(1f, t, 0f), Vec3(-1f, -t, 0f), Vec3(1f, -t, 0f),
            Vec3(0f, -1f, t), Vec3(0f, 1f, t), Vec3(0f, -1f, -t), Vec3(0f, 1f, -t),
            Vec3(t, 0f, -1f), Vec3(t, 0f, 1f), Vec3(-t, 0f, -1f), Vec3(-t, 0f, 1f)
        ).map { it.normalized() }.toMutableList()

        var tris = listOf(
            Triple(0, 11, 5), Triple(0, 5, 1), Triple(0, 1, 7), Triple(0, 7, 10), Triple(0, 10, 11),
            Triple(1, 5, 9), Triple(5, 11, 4), Triple(11, 10, 2), Triple(10, 7, 6), Triple(7, 1, 8),
            Triple(3, 9, 4), Triple(3, 4, 2), Triple(3, 2, 6), Triple(3, 6, 8), Triple(3, 8, 9),
            Triple(4, 9, 5), Triple(2, 4, 11), Triple(6, 2, 10), Triple(8, 6, 7), Triple(9, 8, 1)
        )

        val midCache = HashMap<EdgeKey, Int>()
        fun getMid(a: Int, b: Int): Int {
            val key = EdgeKey.of(a, b)
            return midCache.getOrPut(key) {
                val m = ((raw[a] + raw[b]) * 0.5f).normalized()
                raw.add(m)
                raw.lastIndex
            }
        }

        repeat(subdivisions.coerceIn(0, 3)) {
            midCache.clear()
            val next = mutableListOf<Triple<Int, Int, Int>>()
            for ((a, b, c) in tris) {
                val ab = getMid(a, b)
                val bc = getMid(b, c)
                val ca = getMid(c, a)
                next.add(Triple(a, ab, ca))
                next.add(Triple(b, bc, ab))
                next.add(Triple(c, ca, bc))
                next.add(Triple(ab, bc, ca))
            }
            tris = next
        }

        val verts = raw.map { Vec3(it.x * radius, it.y * radius + radius, it.z * radius) }
        val faces = tris.map { (a, b, c) ->
            MeshFace(listOf(a, b, c))
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createCylinder(radius: Float = 0.7f, height: Float = 1.6f, segments: Int = 20): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        for (i in 0 until segments) {
            val a = (2.0 * PI * i / segments)
            verts.add(Vec3(cos(a).toFloat() * radius, 0f, sin(a).toFloat() * radius))
        }
        for (i in 0 until segments) {
            val a = (2.0 * PI * i / segments)
            verts.add(Vec3(cos(a).toFloat() * radius, height, sin(a).toFloat() * radius))
        }
        val bottomCenter = verts.size
        verts.add(Vec3(0f, 0f, 0f))
        val topCenter = verts.size
        verts.add(Vec3(0f, height, 0f))

        for (i in 0 until segments) {
            val next = (i + 1) % segments
            val u0 = i.toFloat() / segments
            val u1 = (i + 1).toFloat() / segments
            faces.add(
                MeshFace(
                    listOf(i, next, next + segments, i + segments),
                    listOf(Vec2(u0, 0f), Vec2(u1, 0f), Vec2(u1, 1f), Vec2(u0, 1f))
                )
            )
            faces.add(MeshFace(listOf(bottomCenter, next, i)))
            faces.add(MeshFace(listOf(topCenter, i + segments, next + segments)))
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createCone(radius: Float = 0.8f, height: Float = 1.7f, segments: Int = 20): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        for (i in 0 until segments) {
            val a = 2.0 * PI * i / segments
            verts.add(Vec3(cos(a).toFloat() * radius, 0f, sin(a).toFloat() * radius))
        }
        val apex = verts.size
        verts.add(Vec3(0f, height, 0f))
        val baseCenter = verts.size
        verts.add(Vec3(0f, 0f, 0f))

        for (i in 0 until segments) {
            val next = (i + 1) % segments
            faces.add(MeshFace(listOf(i, next, apex)))
            faces.add(MeshFace(listOf(baseCenter, next, i)))
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    private fun noise(p: Vec3): Float =
        sin(p.x * 3.1f + p.y * 1.7f) * sin(p.y * 2.9f + p.z * 2.3f) + 0.5f * sin(p.z * 6.7f + p.x * 5.3f)

    /** Pedra: esfera irregular com faces lascadas e base achatada. */
    private fun createRock(radius: Float): EditableMesh {
        val cuts = listOf(
            Vec3(1f, 0.3f, 0.2f), Vec3(-0.6f, 0.8f, 0.3f), Vec3(0.1f, 0.5f, -1f),
            Vec3(-0.8f, -0.1f, -0.5f), Vec3(0.3f, 0.2f, 1f), Vec3(0f, -1f, 0f)
        ).map { it.normalized() }
        return createCubeSphere(28, radius, smooth = false) { d ->
            var p = d * (1f + 0.16f * noise(d))
            for (n in cuts) {
                val extra = p.dot(n) - if (n.y < -0.9f) 0.55f else 0.82f
                if (extra > 0f) p -= n * (extra * 0.93f)
            }
            Vec3(p.x * 1.15f, p.y * 0.8f, p.z)
        }
    }

    /** Chão denso, com leve relevo, pronto para esculpir. */
    private fun createGround(size: Float): EditableMesh {
        val plane = createPlane(size, 64)
        val verts = plane.vertices.map { Vec3(it.x, 0.03f * noise(it), it.z) }
        return EditableMesh(vertices = verts, faces = plane.faces, smoothShading = true)
    }

    /** Cartola: perfil (raio, altura) girado em torno do eixo Y. */
    private fun createTopHat(scale: Float, segments: Int = 48): EditableMesh {
        val corners = listOf(
            0f to 0f, 1.0f to 0f, 1.06f to 0.05f, 1.0f to 0.1f, 0.6f to 0.1f,
            0.58f to 0.22f, 0.64f to 1.08f, 0.6f to 1.13f, 0f to 1.13f
        )
        val profile = mutableListOf(corners.first())
        for ((a, b) in corners.zipWithNext()) {
            val steps = (hypot(b.first - a.first, b.second - a.second) / 0.1f).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val t = i / steps.toFloat()
                profile.add((a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t))
            }
        }
        val verts = mutableListOf<Vec3>()
        val rings = profile.map { (r, y) ->
            val count = if (r == 0f) 1 else segments
            val start = verts.size
            for (j in 0 until count) {
                val angle = j * 6.2831855f / segments
                verts.add(Vec3(r * cos(angle), y, r * sin(angle)) * scale)
            }
            IntArray(segments) { start + if (count == 1) 0 else it }
        }
        val faces = mutableListOf<MeshFace>()
        for ((low, high) in rings.zipWithNext()) {
            for (j in 0 until segments) {
                val k = (j + 1) % segments
                faces.add(MeshFace(listOf(low[j], high[j], high[k], low[k]).distinct()))
            }
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createPlane(size: Float = 2.4f, segments: Int = 4): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        val half = size * 0.5f
        val step = size / segments
        for (z in 0..segments) {
            for (x in 0..segments) {
                verts.add(Vec3(-half + x * step, 0f, -half + z * step))
            }
        }
        val row = segments + 1
        for (z in 0 until segments) {
            for (x in 0 until segments) {
                val a = z * row + x
                val b = a + 1
                val c = b + row
                val d = a + row
                faces.add(
                    MeshFace(
                        listOf(a, d, c, b),
                        listOf(
                            Vec2(x.toFloat() / segments, z.toFloat() / segments),
                            Vec2(x.toFloat() / segments, (z + 1).toFloat() / segments),
                            Vec2((x + 1).toFloat() / segments, (z + 1).toFloat() / segments),
                            Vec2((x + 1).toFloat() / segments, z.toFloat() / segments)
                        )
                    )
                )
            }
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createTorus(majorRadius: Float = 0.72f, minorRadius: Float = 0.28f, segments: Int = 24, rings: Int = 14): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        val cy = minorRadius + 0.05f
        for (i in 0 until segments) {
            val u = 2.0 * PI * i / segments
            val cosU = cos(u).toFloat(); val sinU = sin(u).toFloat()
            for (j in 0 until rings) {
                val v = 2.0 * PI * j / rings
                val cosV = cos(v).toFloat(); val sinV = sin(v).toFloat()
                val r = majorRadius + minorRadius * cosV
                verts.add(Vec3(r * cosU, cy + minorRadius * sinV, r * sinU))
            }
        }
        for (i in 0 until segments) {
            val ni = (i + 1) % segments
            for (j in 0 until rings) {
                val nj = (j + 1) % rings
                val a = i * rings + j
                val b = ni * rings + j
                val c = ni * rings + nj
                val d = i * rings + nj
                faces.add(MeshFace(listOf(a, b, c, d)))
            }
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = true)
    }

    fun createCircle(radius: Float = 0.9f, segments: Int = 24): EditableMesh {
        val verts = mutableListOf<Vec3>()
        verts.add(Vec3(0f, 0.02f, 0f))
        for (i in 0 until segments) {
            val a = 2.0 * PI * i / segments
            verts.add(Vec3(cos(a).toFloat() * radius, 0.02f, sin(a).toFloat() * radius))
        }
        val faces = (0 until segments).map { i ->
            val next = (i + 1) % segments
            MeshFace(listOf(0, next + 1, i + 1))
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createPyramid(baseSize: Float = 1.4f, height: Float = 1.6f): EditableMesh {
        val h = baseSize * 0.5f
        val verts = listOf(
            Vec3(-h, 0f, h), Vec3(h, 0f, h), Vec3(h, 0f, -h), Vec3(-h, 0f, -h),
            Vec3(0f, height, 0f)
        )
        val faces = listOf(
            MeshFace(listOf(0, 1, 4)),
            MeshFace(listOf(1, 2, 4)),
            MeshFace(listOf(2, 3, 4)),
            MeshFace(listOf(3, 0, 4)),
            MeshFace(listOf(3, 2, 1, 0))
        )
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }
}
