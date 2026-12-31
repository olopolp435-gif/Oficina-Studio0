package com.example

import com.example.core.Vec3
import com.example.geometry.Primitives
import com.example.sculpt.SculptBrush
import com.example.sculpt.SculptEngine
import com.example.sculpt.SculptSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SculptEngineTest {

    @Test
    fun allElevenBrushesModifyMeshOrMask() {
        assertEquals("Should expose 12 sculpt brushes", 12, SculptBrush.entries.size)
        val sphere = Primitives.createUvSphere(1.0f, 16, 12)
        // Find top-most vertex for reliable hit point
        val top = sphere.vertices.maxBy { it.y }

        for (brush in SculptBrush.entries.filter { it != SculptBrush.TRIM }) {
            val result = SculptEngine.applyStroke(
                mesh = sphere,
                hitPointLocal = top,
                brushNormalLocal = Vec3.UP,
                dragDeltaLocal = Vec3(0.25f, 0.12f, 0.05f),
                pressure = 1.0f,
                settings = SculptSettings(
                    activeBrush = brush,
                    radius = 0.85f,
                    strength = 0.75f,
                    smoothness = 0.7f,
                    symmetryX = false
                )
            )
            if (brush == SculptBrush.MASK) {
                assertTrue("MASK brush must paint vertex masks", result.vertexMasks.any { it > 0.05f })
                val buffers = result.buildRenderBuffers()
                assertEquals(result.triangleCount * 3, buffers.masks.size)
                assertTrue("Render mask buffer must carry painted mask values", buffers.masks.any { it > 0.05f })
            } else if (brush == SculptBrush.SCRAPE) {
                // Scrape removes bumps ABOVE local average plane: elevate top vertex slightly first
                val bumpyVerts = sphere.vertices.toMutableList()
                val topIdx = sphere.vertices.indexOfFirst { it == top }
                bumpyVerts[topIdx] = top + Vec3(0f, 0.35f, 0f)
                val bumpy = sphere.withVersionBump(vertices = bumpyVerts)
                val scraped = SculptEngine.applyStroke(
                    mesh = bumpy,
                    hitPointLocal = bumpyVerts[topIdx],
                    brushNormalLocal = Vec3.UP,
                    dragDeltaLocal = Vec3(0.2f, 0f, 0f),
                    pressure = 1.0f,
                    settings = SculptSettings(activeBrush = SculptBrush.SCRAPE, radius = 0.85f, strength = 0.85f, symmetryX = false)
                )
                assertTrue("SCRAPE must lower vertices above the local plane", scraped.vertices[topIdx].y < bumpyVerts[topIdx].y)
            } else {
                assertTrue("${brush.name} brush must deform geometry", result.vertices != sphere.vertices)
            }
        }
    }

    @Test
    fun touchPressureScalesBrushDisplacement() {
        val sphere = Primitives.createUvSphere(1.0f, 14, 10)
        val top = sphere.vertices.maxBy { it.y }
        val topIdx = sphere.vertices.indexOfFirst { it == top }
        val cfg = SculptSettings(activeBrush = SculptBrush.DRAW, radius = 0.75f, strength = 0.6f, useTouchPressure = true, symmetryX = false)

        val light = SculptEngine.applyStroke(sphere, top, Vec3.UP, Vec3.ZERO, pressure = 0.25f, settings = cfg)
        val heavy = SculptEngine.applyStroke(sphere, top, Vec3.UP, Vec3.ZERO, pressure = 1.0f, settings = cfg)

        val dLight = light.vertices[topIdx].distanceTo(top)
        val dHeavy = heavy.vertices[topIdx].distanceTo(top)
        assertTrue("Higher pressure ($dHeavy) must displace more than light pressure ($dLight)", dHeavy > dLight * 2.0f)
    }

    @Test
    fun subdivisionSurfaceRoundsCubeAndQuadruplesFaces() {
        val cube = Primitives.createCube(1.6f, 0)
        val center = cube.computeCenter()
        val origMaxDist = cube.vertices.maxOf { it.distanceTo(center) }

        val sub = SculptEngine.subdivisionSurface(cube, levels = 1)
        assertEquals("Catmull-Clark on 6-face cube produces 24 quads", 24, sub.faceCount)
        assertEquals("Catmull-Clark on cube produces 26 vertices", 26, sub.vertexCount)
        val subMaxDist = sub.vertices.maxOf { it.distanceTo(center) }
        assertTrue("Corner vertices should pull inward ($subMaxDist < $origMaxDist) to round the cube", subMaxDist < origMaxDist)
    }

    @Test
    fun dyntopoRefinesEdgesInsideBrushRadius() {
        val cube = Primitives.createCube(2.0f, 0)
        val refined = SculptEngine.refineLocalTopology(
            mesh = cube,
            center = cube.vertices.first(),
            radius = 1.5f,
            maxEdgeLength = 0.4f,
            symmetryX = false
        )
        assertTrue("Dyntopo should increase triangle count inside brush radius", refined.triangleCount > cube.triangleCount)
    }

    @Test
    fun dyntopoDoesNotPartiallySplitFacesWhenTriangleBudgetIsTooSmall() {
        val cube = Primitives.createCube(2.0f, 0)
        val result = SculptEngine.refineLocalTopology(
            mesh = cube,
            center = Vec3.ZERO,
            radius = 10f,
            maxEdgeLength = 0.2f,
            symmetryX = false,
            maxTriangles = 18
        )

        // The complete affected patch needs more than 18 triangles. Keeping the
        // original mesh avoids T-junctions caused by stopping halfway through it.
        assertEquals(cube.vertices, result.vertices)
        assertEquals(cube.faces, result.faces)
        assertTrue(result.triangleCount <= 18)
    }

    @Test
    fun voxelRemeshProducesValidQuadMesh() {
        val sphere = Primitives.createIcosphere(1.0f, 1)
        val remeshed = SculptEngine.voxelRemesh(sphere, voxelSize = 0.34f, maxCellsPerAxis = 18)
        assertTrue("Voxel remesh must produce vertices", remeshed.vertexCount > 12)
        assertTrue("Voxel remesh must produce quad faces", remeshed.faceCount > 12)
        assertTrue("All remesh faces should be valid quads", remeshed.faces.all { it.vertexIndices.size == 4 })
        val normals = remeshed.computeVertexNormals()
        assertEquals(remeshed.vertexCount, normals.size)
        assertTrue("Normals must be finite unit-ish vectors", normals.all { it.length() > 0.5f && !it.x.isNaN() })
    }
}
