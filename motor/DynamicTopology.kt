package com.example.sculpt

import com.example.core.Vec3
import com.example.geometry.EdgeKey
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal object DynamicTopology {

    /**
     * Real Dynamic Topology local refinement: splits edges inside the sculpt brush radius
     * that exceed maxEdgeLength into finer triangles so detail grows dynamically under the finger.
     */
    fun refineLocalTopology(
        mesh: EditableMesh,
        center: Vec3,
        radius: Float,
        maxEdgeLength: Float,
        symmetryX: Boolean,
        maxTriangles: Int = 14000
    ): EditableMesh {
        if (mesh.triangleCount >= maxTriangles) return mesh
        val verts = mesh.vertices.toMutableList()
        val masks = mesh.vertexMasks.toMutableList().let {
            if (it.size == verts.size) it else MutableList(verts.size) { 0f }
        }
        val midCache = HashMap<EdgeKey, Int>()
        val centers = if (symmetryX) listOf(center, Vec3(-center.x, center.y, center.z)) else listOf(center)
        var changed = false

        fun shouldSplit(a: Int, b: Int): Boolean {
            val va = verts[a]
            val vb = verts[b]
            val mid = (va + vb) * 0.5f
            return va.distanceTo(vb) > maxEdgeLength &&
                centers.any { mid.distanceTo(it) <= radius * 1.1f }
        }

        fun getMid(a: Int, b: Int): Int {
            val key = EdgeKey.of(a, b)
            return midCache.getOrPut(key) {
                changed = true
                verts.add((verts[a] + verts[b]) * 0.5f)
                masks.add((masks.getOrElse(a) { 0f } + masks.getOrElse(b) { 0f }) * 0.5f)
                verts.lastIndex
            }
        }

        val splitFaces = mesh.faces.map { face ->
            val idxs = face.vertexIndices
            when (idxs.size) {
                4 -> shouldSplit(idxs[0], idxs[1]) || shouldSplit(idxs[1], idxs[2]) ||
                    shouldSplit(idxs[2], idxs[3]) || shouldSplit(idxs[3], idxs[0])
                3 -> shouldSplit(idxs[0], idxs[1]) || shouldSplit(idxs[1], idxs[2]) ||
                    shouldSplit(idxs[2], idxs[0])
                else -> false
            }
        }
        val addedTriangles = mesh.faces.indices.sumOf { index ->
            if (!splitFaces[index]) 0 else when (mesh.faces[index].vertexIndices.size) {
                4 -> 6
                3 -> 3
                else -> 0
            }
        }
        // Refine the whole affected patch or none of it. Partially splitting faces
        // at the budget boundary would leave T-junctions along shared edges.
        if (mesh.triangleCount + addedTriangles > maxTriangles) return mesh

        val outFaces = mutableListOf<MeshFace>()

        for ((faceIndex, face) in mesh.faces.withIndex()) {
            val idxs = face.vertexIndices
            if (idxs.size == 4 && splitFaces[faceIndex]) {
                val a = idxs[0]; val b = idxs[1]; val c = idxs[2]; val d = idxs[3]
                val ab = getMid(a, b); val bc = getMid(b, c); val cd = getMid(c, d); val da = getMid(d, a)
                val fc = (verts[a] + verts[b] + verts[c] + verts[d]) * 0.25f
                val fm = (masks[a] + masks[b] + masks[c] + masks[d]) * 0.25f
                val fci = verts.size; verts.add(fc); masks.add(fm)
                outFaces.add(MeshFace(listOf(a, ab, fci, da)))
                outFaces.add(MeshFace(listOf(ab, b, bc, fci)))
                outFaces.add(MeshFace(listOf(fci, bc, c, cd)))
                outFaces.add(MeshFace(listOf(da, fci, cd, d)))
            } else if (idxs.size == 3 && splitFaces[faceIndex]) {
                val a = idxs[0]; val b = idxs[1]; val c = idxs[2]
                val ab = getMid(a, b); val bc = getMid(b, c); val ca = getMid(c, a)
                outFaces.add(MeshFace(listOf(a, ab, ca)))
                outFaces.add(MeshFace(listOf(ab, b, bc)))
                outFaces.add(MeshFace(listOf(ca, bc, c)))
                outFaces.add(MeshFace(listOf(ab, bc, ca)))
            } else {
                outFaces.add(face)
            }
        }
        return if (changed) {
            mesh.withVersionBump(vertices = verts, faces = outFaces, vertexMasks = masks, smoothShading = true)
        } else mesh
    }
}
