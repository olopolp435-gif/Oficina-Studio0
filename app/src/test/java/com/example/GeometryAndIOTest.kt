package com.example

import com.example.core.Vec3
import com.example.geometry.PrimitiveType
import com.example.geometry.Primitives
import com.example.importexport.MeshIO
import com.example.modeling.ModelingOps
import com.example.scene.SceneState
import com.example.sculpt.SculptBrush
import com.example.sculpt.SculptEngine
import com.example.sculpt.SculptSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeometryAndIOTest {

    @Test
    fun allPrimitivesGenerateValidMeshes() {
        for (type in PrimitiveType.entries) {
            val mesh = Primitives.create(type)
            assertTrue("${type.name} should have vertices", mesh.vertexCount > 0)
            assertTrue("${type.name} should have faces", mesh.faceCount > 0)
            assertTrue("${type.name} should have triangles", mesh.triangleCount > 0)
        }
    }

    @Test
    fun modelingOperationsMutateTopology() {
        val cube = Primitives.createCube(1.6f, 0)
        val extruded = ModelingOps.extrudeSelectedFaces(cube, 0.5f)
        assertTrue("Extrude should add vertices", extruded.vertexCount > cube.vertexCount)
        assertTrue("Extrude should add faces", extruded.faceCount > cube.faceCount)

        val subdivided = ModelingOps.subdivideAll(cube)
        assertEquals("Subdivided cube should have 24 quad faces", 24, subdivided.faceCount)

        val inset = ModelingOps.insetSelectedFaces(cube, 0.3f)
        assertTrue("Inset should increase face count", inset.faceCount > cube.faceCount)

        val mirrored = ModelingOps.mirrorX(cube)
        assertTrue("Mirror should increase face count", mirrored.faceCount > cube.faceCount)
    }

    @Test
    fun sculptBrushDisplacesVertices() {
        val sphere = Primitives.createIcosphere(1.0f, 1)
        val sculpted = SculptEngine.applyStroke(
            mesh = sphere,
            hitPointLocal = Vec3(0f, 2f, 0f),
            brushNormalLocal = Vec3(0f, 1f, 0f),
            dragDeltaLocal = Vec3.ZERO,
            settings = SculptSettings(activeBrush = SculptBrush.DRAW, radius = 0.9f, strength = 0.8f)
        )
        assertTrue("Sculpt stroke should displace at least one vertex", sculpted.vertices != sphere.vertices)
    }

    @Test
    fun objAndStlAndGlbExportProduceRealData() {
        val scene = SceneState.defaultScene()
        val obj = MeshIO.exportOBJ(scene)
        assertTrue("OBJ must contain vertices", obj.contains("\nv "))
        assertTrue("OBJ must contain faces", obj.contains("\nf "))

        val reimported = MeshIO.importOBJ(obj)
        assertEquals("OBJ roundtrip vertex count", 8, reimported.vertexCount)

        val stl = MeshIO.exportSTLBinary(scene)
        assertTrue("Binary STL for cube must be 84 + 12*50 bytes", stl.size == 84 + 12 * 50)

        val stlImported = MeshIO.importSTL(stl)
        assertEquals("STL roundtrip triangle count", 12, stlImported.faceCount)

        val glb = MeshIO.exportGLB(scene)
        assertTrue("GLB magic header must be 'glTF'", glb.size > 100 && glb[0] == 'g'.code.toByte())
    }
}
