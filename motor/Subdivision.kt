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

internal object Subdivision {

    /**
     * Real Catmull-Clark-inspired Subdivision Surface that adds quad density AND
     * smoothly rounds edges so primitives (Cube, Cylinder) become organic clay shapes.
     */
    fun subdivisionSurface(mesh: EditableMesh, levels: Int = 1, maxTriangles: Int = 14000): EditableMesh {
        var cur = mesh
        repeat(levels.coerceIn(1, 3)) {
            if (cur.triangleCount >= maxTriangles) return cur
            val verts = cur.vertices.toMutableList()
            val masks = cur.vertexMasks.toMutableList().let {
                if (it.size == verts.size) it else MutableList(verts.size) { 0f }
            }
            val origCount = cur.vertexCount

            // 1. Face points
            val facePts = cur.faces.map { f ->
                val c = f.center(cur.vertices)
                val m = if (f.vertexIndices.isNotEmpty()) {
                    f.vertexIndices.map { masks.getOrElse(it) { 0f } }.average().toFloat()
                } else 0f
                verts.add(c)
                masks.add(m)
                verts.lastIndex
            }

            // Build edge -> adjacent faces map
            val edgeFaces = HashMap<EdgeKey, MutableList<Int>>()
            val vertexFaces = Array(origCount) { mutableListOf<Int>() }
            val vertexEdges = Array(origCount) { HashSet<Int>() }

            cur.faces.forEachIndexed { fi, f ->
                val idxs = f.vertexIndices
                for (i in idxs.indices) {
                    val a = idxs[i]
                    val b = idxs[(i + 1) % idxs.size]
                    if (a in 0 until origCount) {
                        vertexFaces[a].add(fi)
                        vertexEdges[a].add(b)
                    }
                    if (b in 0 until origCount) vertexEdges[b].add(a)
                    edgeFaces.getOrPut(EdgeKey.of(a, b)) { mutableListOf() }.add(fi)
                }
            }

            // 2. Edge points
            val edgePts = HashMap<EdgeKey, Int>()
            for ((edge, adjFaces) in edgeFaces) {
                val va = cur.vertices[edge.a]
                val vb = cur.vertices[edge.b]
                val ep = if (adjFaces.size == 2) {
                    (va + vb + verts[facePts[adjFaces[0]]] + verts[facePts[adjFaces[1]]]) * 0.25f
                } else {
                    (va + vb) * 0.5f
                }
                val em = (masks.getOrElse(edge.a) { 0f } + masks.getOrElse(edge.b) { 0f }) * 0.5f
                verts.add(ep)
                masks.add(em)
                edgePts[edge] = verts.lastIndex
            }

            // 3. Relax original vertices using Catmull-Clark rule (F + 2R + (n-3)P) / n
            for (vIdx in 0 until origCount) {
                val p = cur.vertices[vIdx]
                val adjF = vertexFaces[vIdx]
                val adjN = vertexEdges[vIdx]
                val n = adjF.size
                if (n < 3 || adjN.size < 3) continue
                var fAvg = Vec3.ZERO
                for (fi in adjF) fAvg += verts[facePts[fi]]
                fAvg /= n.toFloat()

                var rAvg = Vec3.ZERO
                for (nb in adjN) rAvg += (p + cur.vertices[nb]) * 0.5f
                rAvg /= adjN.size.toFloat()

                val nf = n.toFloat()
                verts[vIdx] = (fAvg + rAvg * 2f + p * (nf - 3f)) / nf
            }

            // 4. Rebuild quad faces
            val outFaces = mutableListOf<MeshFace>()
            cur.faces.forEachIndexed { fi, f ->
                val fp = facePts[fi]
                val idxs = f.vertexIndices
                for (i in idxs.indices) {
                    val v = idxs[i]
                    val prev = idxs[(i - 1 + idxs.size) % idxs.size]
                    val next = idxs[(i + 1) % idxs.size]
                    val ePrev = edgePts[EdgeKey.of(prev, v)] ?: continue
                    val eNext = edgePts[EdgeKey.of(v, next)] ?: continue
                    outFaces.add(MeshFace(listOf(v, eNext, fp, ePrev)))
                }
            }
            cur = cur.withVersionBump(vertices = verts, faces = outFaces, vertexMasks = masks, smoothShading = true)
        }
        return cur
    }
}
