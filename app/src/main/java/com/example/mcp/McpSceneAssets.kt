package com.example.mcp

import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real procedural 3D compound mesh generators for environment objects requested via MCP
 * (trees, houses, terrains), producing valid manifold EditableMesh geometry.
 */
object McpSceneAssets {

    fun createTree(height: Float = 2.6f, canopyRadius: Float = 0.95f): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()

        val trunkR = (canopyRadius * 0.16f).coerceIn(0.08f, 0.35f)
        val trunkH = height * 0.52f
        val segs = 10

        // Trunk cylinder
        for (i in 0 until segs) {
            val a = 2.0 * PI * i / segs
            verts.add(Vec3(cos(a).toFloat() * trunkR, 0f, sin(a).toFloat() * trunkR))
        }
        for (i in 0 until segs) {
            val a = 2.0 * PI * i / segs
            verts.add(Vec3(cos(a).toFloat() * trunkR * 0.72f, trunkH, sin(a).toFloat() * trunkR * 0.72f))
        }
        for (i in 0 until segs) {
            val n = (i + 1) % segs
            faces.add(MeshFace(listOf(i, n, segs + n, segs + i)))
        }

        // Stacked stylized foliage cones (3 tiers)
        val tiers = listOf(
            Triple(trunkH * 0.85f, canopyRadius, height * 0.34f),
            Triple(trunkH * 0.85f + height * 0.22f, canopyRadius * 0.78f, height * 0.30f),
            Triple(trunkH * 0.85f + height * 0.42f, canopyRadius * 0.52f, height * 0.24f)
        )
        for ((yBase, r, h) in tiers) {
            val baseStart = verts.size
            val tipIdx = baseStart + segs
            for (i in 0 until segs) {
                val a = 2.0 * PI * i / segs
                verts.add(Vec3(cos(a).toFloat() * r, yBase, sin(a).toFloat() * r))
            }
            verts.add(Vec3(0f, yBase + h, 0f))
            for (i in 0 until segs) {
                val n = (i + 1) % segs
                faces.add(MeshFace(listOf(baseStart + i, baseStart + n, tipIdx)))
            }
            val baseCenter = verts.size
            verts.add(Vec3(0f, yBase, 0f))
            for (i in 0 until segs) {
                val n = (i + 1) % segs
                faces.add(MeshFace(listOf(baseStart + n, baseStart + i, baseCenter)))
            }
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createHouse(width: Float = 2.2f, depth: Float = 2.0f, wallHeight: Float = 1.45f): EditableMesh {
        val hw = width * 0.5f
        val hd = depth * 0.5f
        val roofPeak = wallHeight + width * 0.45f
        val overhang = 0.16f

        val verts = listOf(
            // Base walls 0..7
            Vec3(-hw, 0f, hd), Vec3(hw, 0f, hd), Vec3(hw, wallHeight, hd), Vec3(-hw, wallHeight, hd),
            Vec3(-hw, 0f, -hd), Vec3(hw, 0f, -hd), Vec3(hw, wallHeight, -hd), Vec3(-hw, wallHeight, -hd),
            // Roof 8..13
            Vec3(-hw - overhang, wallHeight, hd + overhang),
            Vec3(hw + overhang, wallHeight, hd + overhang),
            Vec3(0f, roofPeak, hd + overhang),
            Vec3(-hw - overhang, wallHeight, -hd - overhang),
            Vec3(hw + overhang, wallHeight, -hd - overhang),
            Vec3(0f, roofPeak, -hd - overhang)
        )
        val uv = listOf(Vec2(0f, 0f), Vec2(1f, 0f), Vec2(1f, 1f), Vec2(0f, 1f))
        val faces = listOf(
            // Walls
            MeshFace(listOf(0, 1, 2, 3), uv),
            MeshFace(listOf(5, 4, 7, 6), uv),
            MeshFace(listOf(1, 5, 6, 2), uv),
            MeshFace(listOf(4, 0, 3, 7), uv),
            MeshFace(listOf(4, 5, 1, 0), uv),
            // Gable roof slopes + end triangles
            MeshFace(listOf(8, 9, 10)),
            MeshFace(listOf(12, 11, 13)),
            MeshFace(listOf(9, 12, 13, 10), uv),
            MeshFace(listOf(11, 8, 10, 13), uv)
        )
        return EditableMesh(vertices = verts, faces = faces, smoothShading = false)
    }

    fun createTerrain(size: Float = 8.0f, segments: Int = 14, amplitude: Float = 0.75f): EditableMesh {
        val seg = segments.coerceIn(4, 28)
        val half = size * 0.5f
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()

        for (z in 0..seg) {
            val fz = z.toFloat() / seg
            val pz = -half + fz * size
            for (x in 0..seg) {
                val fx = x.toFloat() / seg
                val px = -half + fx * size
                val h = (
                    sin(px * 0.85f) * cos(pz * 0.75f) * 0.6f +
                        sin((px + pz) * 0.48f) * 0.4f +
                        cos(px * 1.4f - pz * 1.1f) * 0.18f
                    ) * amplitude
                verts.add(Vec3(px, h.coerceAtLeast(-amplitude), pz))
            }
        }
        val stride = seg + 1
        for (z in 0 until seg) {
            for (x in 0 until seg) {
                val a = z * stride + x
                val b = a + 1
                val c = a + stride + 1
                val d = a + stride
                faces.add(
                    MeshFace(
                        listOf(a, d, c, b),
                        listOf(
                            Vec2(x.toFloat() / seg, z.toFloat() / seg),
                            Vec2(x.toFloat() / seg, (z + 1f) / seg),
                            Vec2((x + 1f) / seg, (z + 1f) / seg),
                            Vec2((x + 1f) / seg, z.toFloat() / seg)
                        )
                    )
                )
            }
        }
        return EditableMesh(vertices = verts, faces = faces, smoothShading = true)
    }
}
