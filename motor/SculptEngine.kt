// SPDX-License-Identifier: GPL-2.0-or-later
// Curva de queda, Draw e Clay adaptados do Blender (Copyright Blender Authors).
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
        // No meio do modelo, uma pincelada só (duas sobrepostas criavam um vinco)
        val centers = if (settings.symmetryX && abs(hitPointLocal.x) < radius * 0.25f) {
            listOf(Vec3(0f, hitPointLocal.y, hitPointLocal.z))
        } else if (settings.symmetryX) {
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

        val neighbors = if (settings.activeBrush == SculptBrush.SMOOTH) neighborsOf(workingMesh) else emptyArray()

        // Orthogonal ribbon basis for Clay Strips aligned with drag direction
        val dragDir = if (dragDeltaLocal.lengthSq() > 1e-6f) dragDeltaLocal.normalized() else Vec3(1f, 0f, 0f)
        val normUnit = brushNormalLocal.normalized()
        var stripTangent = (dragDir - normUnit * dragDir.dot(normUnit))
        stripTangent = if (stripTangent.lengthSq() > 1e-6f) stripTangent.normalized() else Vec3(1f, 0f, 0f)
        val stripBitangent = normUnit.cross(stripTangent).normalized()

        for (cIdx in centers.indices) {
            val center = centers[cIdx]
            val faceDir = if (cIdx == 0) normUnit else Vec3(-normUnit.x, normUnit.y, normUnit.z)
            // Direção média da região, e não de uma única face: evita traço torto
            var areaSum = Vec3.ZERO
            for (i in verts.indices) if (verts[i].distanceTo(center) <= radius) areaSum += normals[i]
            val mirNorm = if (areaSum.lengthSq() > 1e-6f) areaSum.normalized() else faceDir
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
                // Curva "Smooth" do Blender: 3x² - 2x³
                val x = 1f - t
                val falloff = x * x * (3f - 2f * x)
                val weight = falloff * effectiveStrength * maskFactor
                if (weight <= 0.0001f) continue

                when (settings.activeBrush) {
                    SculptBrush.DRAW -> {
                        // Como no Blender: o relevo é proporcional ao raio do pincel
                        verts[i] = p + mirNorm * (radius * weight * 0.25f * sign)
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
                        val target = mirAvg + mirNorm * (radius * 0.15f * sign)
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
        // Autosuavização: o que dá a sensação de massinha
        if (settings.activeBrush == SculptBrush.DRAW || settings.activeBrush == SculptBrush.INFLATE ||
            settings.activeBrush == SculptBrush.CLAY || settings.activeBrush == SculptBrush.CLAY_STRIPS
        ) {
            val around = neighborsOf(workingMesh)
            val source = verts.toList()
            for (i in source.indices) {
                if (around[i].isEmpty()) continue
                val dist = centers.minOf { source[i].distanceTo(it) }
                if (dist >= radius) continue
                var avg = Vec3.ZERO
                for (j in around[i]) avg += source[j]
                avg /= around[i].size.toFloat()
                val amount = 0.3f * settings.smoothness * effectiveStrength * (1f - dist / radius) * (1f - masks[i])
                verts[i] = source[i].lerp(avg, amount.coerceIn(0f, 0.5f))
            }
        }
        return workingMesh.withVersionBump(vertices = verts, vertexMasks = masks, smoothShading = true)
    }

    fun clearMask(mesh: EditableMesh): EditableMesh =
        mesh.withVersionBump(vertexMasks = List(mesh.vertexCount) { 0f })

    fun subdivisionSurface(mesh: EditableMesh, levels: Int = 1, maxTriangles: Int = 14000): EditableMesh =
        Subdivision.subdivisionSurface(mesh, levels, maxTriangles)

    fun refineLocalTopology(
        mesh: EditableMesh, center: Vec3, radius: Float, maxEdgeLength: Float,
        symmetryX: Boolean, maxTriangles: Int = 14000
    ): EditableMesh =
        DynamicTopology.refineLocalTopology(mesh, center, radius, maxEdgeLength, symmetryX, maxTriangles)

    fun voxelRemesh(mesh: EditableMesh, voxelSize: Float = 0.22f, maxCellsPerAxis: Int = 26): EditableMesh =
        VoxelRemesh.voxelRemesh(mesh, voxelSize, maxCellsPerAxis)

    // Vizinhança só muda quando a topologia muda, então é reaproveitada entre pinceladas
    private var neighborCache: Triple<List<MeshFace>, Int, Array<HashSet<Int>>>? = null

    private fun neighborsOf(mesh: EditableMesh): Array<HashSet<Int>> {
        neighborCache?.let { (faces, count, result) ->
            if (faces === mesh.faces && count == mesh.vertexCount) return result
        }
        return buildNeighbors(mesh).also { neighborCache = Triple(mesh.faces, mesh.vertexCount, it) }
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
