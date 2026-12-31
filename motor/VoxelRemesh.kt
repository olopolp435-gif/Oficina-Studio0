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

internal object VoxelRemesh {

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
}
