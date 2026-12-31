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

enum class SculptBrush(val label: String) {
    DRAW("Draw"),
    SMOOTH("Smooth"),
    GRAB("Grab"),
    INFLATE("Inflate"),
    CLAY("Clay"),
    CLAY_STRIPS("Clay Strips"),
    CREASE("Crease"),
    FLATTEN("Flatten"),
    PINCH("Pinch"),
    SCRAPE("Scrape"),
    MASK("Mask"),
    TRIM("Cortar")
}

data class SculptSettings(
    val activeBrush: SculptBrush = SculptBrush.DRAW,
    val radius: Float = 0.55f,
    val strength: Float = 0.45f,
    val smoothness: Float = 0.6f,
    val useTouchPressure: Boolean = true,
    val symmetryX: Boolean = true,
    val invert: Boolean = false,
    val dyntopoEnabled: Boolean = false,
    val dyntopoDetail: Float = 0.28f,
    val voxelSize: Float = 0.24f,
    val maxTriangleBudget: Int = 14000
)

/**
 * Blender-inspired real digital sculpting & remeshing engine operating directly on EditableMesh geometry.
 * Supports 11 real brushes, touch pressure, X-symmetry, Vertex Mask, Dynamic Topology adaptive refinement,
 * Catmull-Clark smoothed Subdivision Surface, and Surface-Nets Voxel Remesh.
 */
object SculptEngine {

    fun applyStroke(
        mesh: EditableMesh,
        hitPointLocal: Vec3,
        brushNormalLocal: Vec3,
        dragDeltaLocal: Vec3,
        pressure: Float = 1.0f,
        settings: SculptSettings
    ): EditableMesh {
        // Trim is a screen-space cut handled by ModelingOps.cutByPlane, not a surface brush.
        if (settings.activeBrush == SculptBrush.TRIM) return mesh

        // Optional Dynamic Topology local refinement before displacing vertices
        val workingMesh = if (settings.dyntopoEnabled &&
            settings.activeBrush != SculptBrush.MASK &&
            settings.activeBrush != SculptBrush.GRAB &&
            mesh.triangleCount < settings.maxTriangleBudget
        ) {
            refineLocalTopology(
                mesh = mesh,
                center = hitPointLocal,
                radius = settings.radius,
                maxEdgeLength = settings.dyntopoDetail.coerceIn(0.10f, 0.8f),
                symmetryX = settings.symmetryX,
                maxTriangles = settings.maxTriangleBudget
            )
        } else {
            mesh
        }

        val normals = workingMesh.computeVertexNormals()
        val verts = workingMesh.vertices.toMutableList()
        val masks = workingMesh.vertexMasks.toMutableList().let {
            if (it.size == verts.size) it else MutableList(verts.size) { 0f }
        }

        val radius = max(0.08f, settings.radius)
        val effPressure = if (settings.useTouchPressure) {
            if (pressure <= 0.01f) 1.0f else pressure.coerceIn(0.15f, 1.35f)
        } else 1.0f
        val effectiveStrength = (settings.strength * effPressure).coerceIn(0.02f, 1.4f)
        val sign = if (settings.invert) -1f else 1f
        val centers = if (settings.symmetryX) {
            listOf(hitPointLocal, Vec3(-hitPointLocal.x, hitPointLocal.y, hitPointLocal.z))
        } else {
            listOf(hitPointLocal)
        }

        // Precompute local average brush plane (for Flatten, Clay, Clay Strips, Scrape)
        var avgPos = Vec3.ZERO
        var avgCount = 0
        for (p in verts) {
            if (p.distanceTo(hitPointLocal) <= radius) {
                avgPos += p
                avgCount++
            }
        }
        if (avgCount > 0) avgPos /= avgCount.toFloat() else avgPos = hitPointLocal

        val neighbors = if (settings.activeBrush == SculptBrush.SMOOTH) buildNeighbors(workingMesh) else emptyArray()

        // Orthogonal ribbon basis for Clay Strips aligned with drag direction
        val dragDir = if (dragDeltaLocal.lengthSq() > 1e-6f) dragDeltaLocal.normalized() else Vec3(1f, 0f, 0f)
        val normUnit = brushNormalLocal.normalized()
        var stripTangent = (dragDir - normUnit * dragDir.dot(normUnit))
        stripTangent = if (stripTangent.lengthSq() > 1e-6f) stripTangent.normalized() else Vec3(1f, 0f, 0f)
        val stripBitangent = normUnit.cross(stripTangent).normalized()

        for (cIdx in centers.indices) {
            val center = centers[cIdx]
            val mirNorm = if (cIdx == 0) normUnit else Vec3(-normUnit.x, normUnit.y, normUnit.z)
            val mirDelta = if (cIdx == 0) dragDeltaLocal else Vec3(-dragDeltaLocal.x, dragDeltaLocal.y, dragDeltaLocal.z)
            val mirAvg = if (cIdx == 0) avgPos else Vec3(-avgPos.x, avgPos.y, avgPos.z)
            val mirTan = if (cIdx == 0) stripTangent else Vec3(-stripTangent.x, stripTangent.y, stripTangent.z)
            val mirBi = if (cIdx == 0) stripBitangent else Vec3(-stripBitangent.x, stripBitangent.y, stripBitangent.z)

            for (i in verts.indices) {
                val p = verts[i]
                val dist = p.distanceTo(center)
                if (dist > radius) continue

                val maskFactor = if (settings.activeBrush == SculptBrush.MASK) 1f else (1f - masks[i]).coerceIn(0f, 1f)
                if (maskFactor <= 0.001f) continue

                val t = dist / radius
                val softness = settings.smoothness.coerceIn(0.08f, 1f)
                val falloff = exp(-(t * t) * (1.1f + (1f - softness) * 3.8f)) * (1f - t)
                val weight = falloff * effectiveStrength * maskFactor
                if (weight <= 0.0001f) continue

                when (settings.activeBrush) {
                    SculptBrush.DRAW -> {
                        verts[i] = p + mirNorm * (weight * 0.16f * sign)
                    }
                    SculptBrush.INFLATE -> {
                        verts[i] = p + normals[i] * (weight * 0.16f * sign)
                    }
                    SculptBrush.GRAB -> {
                        verts[i] = p + mirDelta * (falloff * effectiveStrength * maskFactor)
                    }
                    SculptBrush.SMOOTH -> {
                        val nb = neighbors.getOrNull(i)
                        if (!nb.isNullOrEmpty()) {
                            var avg = Vec3.ZERO
                            for (j in nb) avg += workingMesh.vertices[j]
                            avg /= nb.size.toFloat()
                            verts[i] = p.lerp(avg, (weight * 0.72f).coerceIn(0f, 0.92f))
                        }
                    }
                    SculptBrush.CLAY -> {
                        val target = mirAvg + mirNorm * (0.09f * sign)
                        val planeDist = (target - p).dot(mirNorm)
                        verts[i] = p + mirNorm * (planeDist * weight * 0.55f)
                    }
                    SculptBrush.CLAY_STRIPS -> {
                        // Square-ish flattened strip profile matching Blender Clay Strips
                        val local = p - center
                        val u = abs(local.dot(mirTan)) / (radius * 0.95f)
                        val v = abs(local.dot(mirBi)) / (radius * 0.58f)
                        if (u <= 1f && v <= 1f) {
                            val stripProfile = (1f - u * u) * (1f - v * v)
                            val targetHeight = 0.11f * sign
                            val currHeight = (p - mirAvg).dot(mirNorm)
                            val delta = (targetHeight - currHeight * 0.45f) * stripProfile * effectiveStrength * maskFactor * 0.52f
                            verts[i] = p + mirNorm * delta
                        }
                    }
                    SculptBrush.FLATTEN -> {
                        val planeDist = (p - mirAvg).dot(mirNorm)
                        verts[i] = p - mirNorm * (planeDist * weight * 0.68f)
                    }
                    SculptBrush.SCRAPE -> {
                        // Removes bumps ABOVE the local plane (or fills peaks when inverted)
                        val planeDist = (p - mirAvg).dot(mirNorm)
                        if ((sign > 0f && planeDist > 0f) || (sign < 0f && planeDist < 0f)) {
                            verts[i] = p - mirNorm * (planeDist * weight * 0.78f)
                        }
                    }
                    SculptBrush.CREASE -> {
                        val toCenter = (center - p) * (weight * 0.18f)
                        verts[i] = p + toCenter - mirNorm * (weight * 0.20f * sign)
                    }
                    SculptBrush.PINCH -> {
                        val toCenter = (center - p) * (weight * 0.30f * sign)
                        verts[i] = p + toCenter
                    }
                    SculptBrush.TRIM -> Unit
                    SculptBrush.MASK -> {
                        masks[i] = (masks[i] + weight * 0.52f * sign).coerceIn(0f, 1f)
                    }
                }
            }
        }
        return workingMesh.withVersionBump(vertices = verts, vertexMasks = masks, smoothShading = true)
    }

    fun clearMask(mesh: EditableMesh): EditableMesh =
        mesh.withVersionBump(vertexMasks = List(mesh.vertexCount) { 0f })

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
        val outFaces = mutableListOf<MeshFace>()
        var changed = false

        fun shouldSplit(a: Int, b: Int): Boolean {
            val va = verts[a]; val vb = verts[b]
            val len = va.distanceTo(vb)
            if (len <= maxEdgeLength) return false
            val mid = (va + vb) * 0.5f
            return centers.any { mid.distanceTo(it) <= radius * 1.1f }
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

        for (face in mesh.faces) {
            if (outFaces.size * 2 >= maxTriangles) {
                outFaces.add(face)
                continue
            }
            val idxs = face.vertexIndices
            if (idxs.size == 4) {
                val a = idxs[0]; val b = idxs[1]; val c = idxs[2]; val d = idxs[3]
                if (shouldSplit(a, b) || shouldSplit(b, c) || shouldSplit(c, d) || shouldSplit(d, a)) {
                    val ab = getMid(a, b); val bc = getMid(b, c); val cd = getMid(c, d); val da = getMid(d, a)
                    val fc = (verts[a] + verts[b] + verts[c] + verts[d]) * 0.25f
                    val fm = (masks[a] + masks[b] + masks[c] + masks[d]) * 0.25f
                    val fci = verts.size; verts.add(fc); masks.add(fm)
                    outFaces.add(MeshFace(listOf(a, ab, fci, da)))
                    outFaces.add(MeshFace(listOf(ab, b, bc, fci)))
                    outFaces.add(MeshFace(listOf(fci, bc, c, cd)))
                    outFaces.add(MeshFace(listOf(da, fci, cd, d)))
                } else {
                    outFaces.add(face)
                }
            } else if (idxs.size == 3) {
                val a = idxs[0]; val b = idxs[1]; val c = idxs[2]
                if (shouldSplit(a, b) || shouldSplit(b, c) || shouldSplit(c, a)) {
                    val ab = getMid(a, b); val bc = getMid(b, c); val ca = getMid(c, a)
                    outFaces.add(MeshFace(listOf(a, ab, ca)))
                    outFaces.add(MeshFace(listOf(ab, b, bc)))
                    outFaces.add(MeshFace(listOf(ca, bc, c)))
                    outFaces.add(MeshFace(listOf(ab, bc, ca)))
                } else {
                    outFaces.add(face)
                }
            } else {
                outFaces.add(face)
            }
        }
        return if (changed) {
            mesh.withVersionBump(vertices = verts, faces = outFaces, vertexMasks = masks, smoothShading = true)
        } else mesh
    }

    /**
     * Real Surface-Nets Voxel Remesh:
     * 1. Evaluates signed occupancy over a uniform 3D voxel grid around the mesh
     * 2. Places one smoothed vertex per surface-crossing cell
     * 3. Emits clean uniform outward-oriented quads between neighboring sign-change voxel edges
     * 4. Re-projects / smooths vertices lightly for crisp uniform Blender-style remesh topology!
     */
    fun voxelRemesh(mesh: EditableMesh, voxelSize: Float = 0.22f, maxCellsPerAxis: Int = 26): EditableMesh {
        if (mesh.faces.isEmpty()) return mesh
        val (bbMin, bbMax) = mesh.computeBoundingBox()
        val ext = bbMax - bbMin
        val maxExt = max(ext.x, max(ext.y, ext.z)).coerceAtLeast(0.5f)
        val vs = max(voxelSize, maxExt / maxCellsPerAxis.toFloat()).coerceAtLeast(0.08f)

        val pad = vs * 2f
        val origin = bbMin - Vec3(pad, pad, pad)
        val nx = (floor((ext.x + pad * 2f) / vs).toInt() + 2).coerceIn(6, maxCellsPerAxis + 4)
        val ny = (floor((ext.y + pad * 2f) / vs).toInt() + 2).coerceIn(6, maxCellsPerAxis + 4)
        val nz = (floor((ext.z + pad * 2f) / vs).toInt() + 2).coerceIn(6, maxCellsPerAxis + 4)

        // Build triangle list for fast SDF distance evaluation
        data class Tri(val a: Vec3, val b: Vec3, val c: Vec3, val n: Vec3)
        val tris = mutableListOf<Tri>()
        for (f in mesh.faces) {
            val idxs = f.vertexIndices
            if (idxs.size < 3) continue
            for (i in 1 until idxs.size - 1) {
                val a = mesh.vertices[idxs[0]]
                val b = mesh.vertices[idxs[i]]
                val c = mesh.vertices[idxs[i + 1]]
                tris.add(Tri(a, b, c, (b - a).cross(c - a).normalized()))
            }
        }
        val sdf = FloatArray(nx * ny * nz)
        fun idx(x: Int, y: Int, z: Int) = x + nx * (y + ny * z)

        // Compute unsigned distance + pseudo-signed orientation from nearest triangle normal
        for (z in 0 until nz) {
            val pz = origin.z + z * vs
            for (y in 0 until ny) {
                val py = origin.y + y * vs
                for (x in 0 until nx) {
                    val px = origin.x + x * vs
                    val p = Vec3(px, py, pz)
                    var bestDistSq = Float.MAX_VALUE
                    var signed = 1f
                    for (t in tris) {
                        val cp = closestPointOnTriangle(p, t.a, t.b, t.c)
                        val dSq = (p - cp).lengthSq()
                        if (dSq < bestDistSq) {
                            bestDistSq = dSq
                            signed = if ((p - cp).dot(t.n) >= 0f) 1f else -1f
                        }
                    }
                    sdf[idx(x, y, z)] = signed * kotlin.math.sqrt(bestDistSq)
                }
            }
        }

        // Surface Nets: place one vertex inside each surface-crossing cell
        val cellVert = IntArray(nx * ny * nz) { -1 }
        val outVerts = mutableListOf<Vec3>()
        val cubeCorners = arrayOf(
            intArrayOf(0, 0, 0), intArrayOf(1, 0, 0), intArrayOf(0, 1, 0), intArrayOf(1, 1, 0),
            intArrayOf(0, 0, 1), intArrayOf(1, 0, 1), intArrayOf(0, 1, 1), intArrayOf(1, 1, 1)
        )
        val cubeEdges = arrayOf(
            intArrayOf(0, 1), intArrayOf(2, 3), intArrayOf(4, 5), intArrayOf(6, 7),
            intArrayOf(0, 2), intArrayOf(1, 3), intArrayOf(4, 6), intArrayOf(5, 7),
            intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7)
        )

        for (z in 0 until nz - 1) {
            for (y in 0 until ny - 1) {
                for (x in 0 until nx - 1) {
                    val vals = FloatArray(8) { c ->
                        val cc = cubeCorners[c]
                        sdf[idx(x + cc[0], y + cc[1], z + cc[2])]
                    }
                    var mask = 0
                    for (c in 0..7) if (vals[c] < 0f) mask = mask or (1 shl c)
                    if (mask == 0 || mask == 255) continue

                    var sum = Vec3.ZERO
                    var hits = 0
                    for (e in cubeEdges) {
                        val v0 = vals[e[0]]; val v1 = vals[e[1]]
                        if ((v0 < 0f) != (v1 < 0f)) {
                            val t = (v0 / (v0 - v1)).coerceIn(0f, 1f)
                            val c0 = cubeCorners[e[0]]; val c1 = cubeCorners[e[1]]
                            sum += Vec3(
                                origin.x + (x + c0[0] + t * (c1[0] - c0[0])) * vs,
                                origin.y + (y + c0[1] + t * (c1[1] - c0[1])) * vs,
                                origin.z + (z + c0[2] + t * (c1[2] - c0[2])) * vs
                            )
                            hits++
                        }
                    }
                    if (hits > 0) {
                        cellVert[idx(x, y, z)] = outVerts.size
                        outVerts.add(sum / hits.toFloat())
                    }
                }
            }
        }

        if (outVerts.isEmpty()) return mesh
        val outFaces = mutableListOf<MeshFace>()

        fun emitQuad(a: Int, b: Int, c: Int, d: Int, flip: Boolean) {
            if (a < 0 || b < 0 || c < 0 || d < 0) return
            outFaces.add(if (flip) MeshFace(listOf(a, d, c, b)) else MeshFace(listOf(a, b, c, d)))
        }

        // Connect neighboring cells sharing each sign-changing voxel edge
        for (z in 1 until nz - 1) {
            for (y in 1 until ny - 1) {
                for (x in 1 until nx - 1) {
                    val v0 = sdf[idx(x, y, z)] < 0f
                    if (x + 1 < nx) {
                        val vx = sdf[idx(x + 1, y, z)] < 0f
                        if (v0 != vx) {
                            emitQuad(
                                cellVert[idx(x, y - 1, z - 1)], cellVert[idx(x, y, z - 1)],
                                cellVert[idx(x, y, z)], cellVert[idx(x, y - 1, z)],
                                flip = !v0
                            )
                        }
                    }
                    if (y + 1 < ny) {
                        val vy = sdf[idx(x, y + 1, z)] < 0f
                        if (v0 != vy) {
                            emitQuad(
                                cellVert[idx(x - 1, y, z - 1)], cellVert[idx(x - 1, y, z)],
                                cellVert[idx(x, y, z)], cellVert[idx(x, y, z - 1)],
                                flip = !v0
                            )
                        }
                    }
                    if (z + 1 < nz) {
                        val vz = sdf[idx(x, y, z + 1)] < 0f
                        if (v0 != vz) {
                            emitQuad(
                                cellVert[idx(x - 1, y - 1, z)], cellVert[idx(x, y - 1, z)],
                                cellVert[idx(x, y, z)], cellVert[idx(x - 1, y, z)],
                                flip = !v0
                            )
                        }
                    }
                }
            }
        }

        if (outFaces.isEmpty()) return mesh
        val remeshed = EditableMesh(vertices = outVerts, faces = outFaces, smoothShading = true)
        return com.example.modeling.ModelingOps.laplacianSmooth(remeshed, factor = 0.28f, iterations = 1)
    }

    private fun closestPointOnTriangle(p: Vec3, a: Vec3, b: Vec3, c: Vec3): Vec3 {
        val ab = b - a; val ac = c - a; val ap = p - a
        val d1 = ab.dot(ap); val d2 = ac.dot(ap)
        if (d1 <= 0f && d2 <= 0f) return a

        val bp = p - b
        val d3 = ab.dot(bp); val d4 = ac.dot(bp)
        if (d3 >= 0f && d4 <= d3) return b

        val vc = d1 * d4 - d3 * d2
        if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
            return a + ab * (d1 / (d1 - d3))
        }

        val cp = p - c
        val d5 = ab.dot(cp); val d6 = ac.dot(cp)
        if (d6 >= 0f && d5 <= d6) return c

        val vb = d5 * d2 - d1 * d6
        if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
            return a + ac * (d2 / (d2 - d6))
        }

        val va = d3 * d6 - d5 * d4
        if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
            val bc = c - b
            return b + bc * ((d4 - d3) / ((d4 - d3) + (d5 - d6)))
        }

        val denom = 1f / (va + vb + vc).coerceAtLeast(1e-8f)
        val v = vb * denom
        val w = vc * denom
        return a + ab * v + ac * w
    }

    private fun buildNeighbors(mesh: EditableMesh): Array<HashSet<Int>> {
        val arr = Array(mesh.vertexCount) { HashSet<Int>() }
        for (f in mesh.faces) {
            val n = f.vertexIndices.size
            for (i in 0 until n) {
                val a = f.vertexIndices[i]
                val b = f.vertexIndices[(i + 1) % n]
                if (a in arr.indices && b in arr.indices) {
                    arr[a].add(b)
                    arr[b].add(a)
                }
            }
        }
        return arr
    }
}
