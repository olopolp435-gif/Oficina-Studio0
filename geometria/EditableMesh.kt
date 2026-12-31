package com.example.geometry

import com.example.core.GeometryMath
import com.example.core.Mat4
import com.example.core.Ray
import com.example.core.Vec2
import com.example.core.Vec3
import kotlin.math.max
import kotlin.math.min

data class EdgeKey(val a: Int, val b: Int) {
    constructor(v1: Int, v2: Int, @Suppress("UNUSED_PARAMETER") normalize: Boolean) :
        this(min(v1, v2), max(v1, v2))

    companion object {
        fun of(v1: Int, v2: Int): EdgeKey = if (v1 <= v2) EdgeKey(v1, v2) else EdgeKey(v2, v1)
    }
}

data class MeshFace(
    val vertexIndices: List<Int>,
    val uvs: List<Vec2> = emptyList()
) {
    fun center(vertices: List<Vec3>): Vec3 {
        if (vertexIndices.isEmpty()) return Vec3.ZERO
        var sum = Vec3.ZERO
        for (idx in vertexIndices) {
            if (idx in vertices.indices) sum += vertices[idx]
        }
        return sum / vertexIndices.size.toFloat()
    }

    fun normal(vertices: List<Vec3>): Vec3 {
        if (vertexIndices.size < 3) return Vec3.UP
        val v0 = vertices[vertexIndices[0]]
        val v1 = vertices[vertexIndices[1]]
        val v2 = vertices[vertexIndices[2]]
        return (v1 - v0).cross(v2 - v0).normalized()
    }

    fun edges(): List<EdgeKey> = List(vertexIndices.size) { i ->
        EdgeKey.of(vertexIndices[i], vertexIndices[(i + 1) % vertexIndices.size])
    }
}

data class RenderBufferData(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    val masks: FloatArray,
    val linePositions: FloatArray,
    val triangleCount: Int,
    val vertexCount: Int
)

/**
 * Editable polygon mesh supporting n-gons/quads/triangles, vertex masks (for sculpting),
 * real normals, UVs, edges, selection sets, and GPU-ready buffer compilation.
 */
data class EditableMesh(
    val vertices: List<Vec3>,
    val faces: List<MeshFace>,
    val vertexMasks: List<Float> = List(vertices.size) { 0f },
    val smoothShading: Boolean = false,
    val selectedVertices: Set<Int> = emptySet(),
    val selectedEdges: Set<EdgeKey> = emptySet(),
    val selectedFaces: Set<Int> = emptySet(),
    val version: Int = 1
) {
    val vertexCount: Int get() = vertices.size
    val faceCount: Int get() = faces.size

    val triangleCount: Int
        get() = faces.sumOf { if (it.vertexIndices.size >= 3) it.vertexIndices.size - 2 else 0 }

    val uniqueEdges: List<EdgeKey> by lazy {
        val set = LinkedHashSet<EdgeKey>(faces.size * 2)
        for (face in faces) {
            val n = face.vertexIndices.size
            for (i in 0 until n) {
                set.add(EdgeKey.of(face.vertexIndices[i], face.vertexIndices[(i + 1) % n]))
            }
        }
        set.toList()
    }

    // A malha é imutável: cada versão calcula as normais uma única vez
    private val cachedVertexNormals: List<Vec3> by lazy { calculateVertexNormals() }

    fun computeVertexNormals(): List<Vec3> = cachedVertexNormals

    private fun calculateVertexNormals(): List<Vec3> {
        val accum = Array(vertices.size) { Vec3.ZERO }
        for (face in faces) {
            val n = face.vertexIndices.size
            if (n < 3) continue
            val fn = face.normal(vertices)
            for (idx in face.vertexIndices) {
                if (idx in accum.indices) accum[idx] = accum[idx] + fn
            }
        }
        return accum.map { if (it.lengthSq() > 1e-8f) it.normalized() else Vec3.UP }
    }

    fun computeBoundingBox(): Pair<Vec3, Vec3> {
        if (vertices.isEmpty()) return Vec3.ZERO to Vec3.ZERO
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        for (v in vertices) {
            if (v.x < minX) minX = v.x; if (v.y < minY) minY = v.y; if (v.z < minZ) minZ = v.z
            if (v.x > maxX) maxX = v.x; if (v.y > maxY) maxY = v.y; if (v.z > maxZ) maxZ = v.z
        }
        return Vec3(minX, minY, minZ) to Vec3(maxX, maxY, maxZ)
    }

    fun computeBoundingRadius(): Float {
        val (mn, mx) = computeBoundingBox()
        return (mx - mn).length() * 0.5f
    }

    fun computeCenter(): Vec3 {
        val (mn, mx) = computeBoundingBox()
        return (mn + mx) * 0.5f
    }

    fun buildRenderBuffers(uvScale: Vec2 = Vec2(1f, 1f), uvOffset: Vec2 = Vec2(0f, 0f)): RenderBufferData {
        val smoothNormals = if (smoothShading) computeVertexNormals() else emptyList()
        val triCount = triangleCount
        val pos = FloatArray(triCount * 9)
        val nrm = FloatArray(triCount * 9)
        val uvArr = FloatArray(triCount * 6)
        val mskArr = FloatArray(triCount * 3)
        var pIdx = 0
        var uIdx = 0
        var mIdx = 0

        for (face in faces) {
            val idxs = face.vertexIndices
            if (idxs.size < 3) continue
            val faceNormal = face.normal(vertices)
            val uvList = face.uvs

            for (i in 1 until idxs.size - 1) {
                val i0 = idxs[0]
                val i1 = idxs[i]
                val i2 = idxs[i + 1]
                if (i0 !in vertices.indices || i1 !in vertices.indices || i2 !in vertices.indices) continue

                val v0 = vertices[i0]; val v1 = vertices[i1]; val v2 = vertices[i2]
                val n0 = if (smoothShading) smoothNormals[i0] else faceNormal
                val n1 = if (smoothShading) smoothNormals[i1] else faceNormal
                val n2 = if (smoothShading) smoothNormals[i2] else faceNormal

                val t0 = uvList.getOrElse(0) { Vec2(v0.x * 0.5f + 0.5f, v0.z * 0.5f + 0.5f) }
                val t1 = uvList.getOrElse(i) { Vec2(v1.x * 0.5f + 0.5f, v1.z * 0.5f + 0.5f) }
                val t2 = uvList.getOrElse(i + 1) { Vec2(v2.x * 0.5f + 0.5f, v2.z * 0.5f + 0.5f) }

                pos[pIdx] = v0.x; pos[pIdx + 1] = v0.y; pos[pIdx + 2] = v0.z
                pos[pIdx + 3] = v1.x; pos[pIdx + 4] = v1.y; pos[pIdx + 5] = v1.z
                pos[pIdx + 6] = v2.x; pos[pIdx + 7] = v2.y; pos[pIdx + 8] = v2.z

                nrm[pIdx] = n0.x; nrm[pIdx + 1] = n0.y; nrm[pIdx + 2] = n0.z
                nrm[pIdx + 3] = n1.x; nrm[pIdx + 4] = n1.y; nrm[pIdx + 5] = n1.z
                nrm[pIdx + 6] = n2.x; nrm[pIdx + 7] = n2.y; nrm[pIdx + 8] = n2.z
                pIdx += 9

                uvArr[uIdx] = t0.x * uvScale.x + uvOffset.x; uvArr[uIdx + 1] = t0.y * uvScale.y + uvOffset.y
                uvArr[uIdx + 2] = t1.x * uvScale.x + uvOffset.x; uvArr[uIdx + 3] = t1.y * uvScale.y + uvOffset.y
                uvArr[uIdx + 4] = t2.x * uvScale.x + uvOffset.x; uvArr[uIdx + 5] = t2.y * uvScale.y + uvOffset.y
                uIdx += 6

                mskArr[mIdx] = vertexMasks.getOrElse(i0) { 0f }
                mskArr[mIdx + 1] = vertexMasks.getOrElse(i1) { 0f }
                mskArr[mIdx + 2] = vertexMasks.getOrElse(i2) { 0f }
                mIdx += 3
            }
        }

        val edges = uniqueEdges
        val linePos = FloatArray(edges.size * 6)
        var lIdx = 0
        for (e in edges) {
            if (e.a in vertices.indices && e.b in vertices.indices) {
                val a = vertices[e.a]; val b = vertices[e.b]
                linePos[lIdx] = a.x; linePos[lIdx + 1] = a.y; linePos[lIdx + 2] = a.z
                linePos[lIdx + 3] = b.x; linePos[lIdx + 4] = b.y; linePos[lIdx + 5] = b.z
                lIdx += 6
            }
        }

        return RenderBufferData(
            positions = pos,
            normals = nrm,
            uvs = uvArr,
            masks = mskArr,
            linePositions = linePos,
            triangleCount = triCount,
            vertexCount = vertices.size
        )
    }

    /** Raycast in world space; returns (distance, faceIndex, hitPointWorld). */
    fun raycast(worldRay: Ray, modelMatrix: Mat4): Triple<Float, Int, Vec3>? {
        val inv = modelMatrix.inverted() ?: return null
        val localOrigin = inv.transformPoint(worldRay.origin)
        val localDir = inv.transformVector(worldRay.direction).normalized()
        val localRay = Ray(localOrigin, localDir)

        var bestT = Float.MAX_VALUE
        var bestFace = -1

        for ((faceIdx, face) in faces.withIndex()) {
            val idxs = face.vertexIndices
            if (idxs.size < 3) continue
            for (i in 1 until idxs.size - 1) {
                val t = GeometryMath.rayTriangleIntersect(
                    localRay,
                    vertices[idxs[0]],
                    vertices[idxs[i]],
                    vertices[idxs[i + 1]]
                )
                if (t != null && t < bestT) {
                    bestT = t
                    bestFace = faceIdx
                }
            }
        }
        if (bestFace < 0) return null
        val hitWorld = modelMatrix.transformPoint(localRay.pointAt(bestT))
        return Triple(hitWorld.distanceTo(worldRay.origin), bestFace, hitWorld)
    }

    fun hitVertex(worldRay: Ray, modelMatrix: Mat4, maxDistance: Float = 0.22f): Int? {
        var bestIdx: Int? = null
        var bestDist = maxDistance
        for (i in vertices.indices) {
            val wp = modelMatrix.transformPoint(vertices[i])
            val d = GeometryMath.pointToRayDistance(wp, worldRay)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    fun hitEdge(worldRay: Ray, modelMatrix: Mat4, maxDistance: Float = 0.2f): EdgeKey? {
        var best: EdgeKey? = null
        var bestDist = maxDistance
        for (e in uniqueEdges) {
            val a = modelMatrix.transformPoint(vertices[e.a])
            val b = modelMatrix.transformPoint(vertices[e.b])
            val mid = (a + b) * 0.5f
            val d = GeometryMath.pointToRayDistance(mid, worldRay)
            if (d < bestDist) {
                bestDist = d
                best = e
            }
        }
        return best
    }

    fun withVersionBump(
        vertices: List<Vec3> = this.vertices,
        faces: List<MeshFace> = this.faces,
        vertexMasks: List<Float> = this.vertexMasks,
        smoothShading: Boolean = this.smoothShading,
        selectedVertices: Set<Int> = this.selectedVertices,
        selectedEdges: Set<EdgeKey> = this.selectedEdges,
        selectedFaces: Set<Int> = this.selectedFaces
    ): EditableMesh = EditableMesh(
        vertices = vertices,
        faces = faces,
        vertexMasks = if (vertexMasks.size == vertices.size) vertexMasks else List(vertices.size) { 0f },
        smoothShading = smoothShading,
        selectedVertices = selectedVertices.filter { it in vertices.indices }.toSet(),
        selectedEdges = selectedEdges.filter { it.a in vertices.indices && it.b in vertices.indices }.toSet(),
        selectedFaces = selectedFaces.filter { it in faces.indices }.toSet(),
        version = this.version + 1
    )
}
