package com.example

import com.example.core.Vec3
import com.example.geometry.Primitives
import com.example.modeling.ModelingOps
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelingRegionTest {
    @Test
    fun extrudingTwoNeighbourFacesCreatesNoInternalWall() {
        val cube = Primitives.createCube()
        val result = ModelingOps.extrudeSelectedFaces(cube.copy(selectedFaces = setOf(0, 4)))
        assertEquals(12, result.faces.size) // 6 originals + 6 border walls
        assertEquals(14, result.vertices.size)
    }

    @Test
    fun cuttingACubeLeavesAClosedSolid() {
        val result = ModelingOps.cutByPlane(Primitives.createCube(), Vec3(0.3f, 0f, 0f), Vec3(1f, 0f, 0f))
        val edges = result.faces.flatMap { f ->
            f.vertexIndices.indices.map { f.vertexIndices[it] to f.vertexIndices[(it + 1) % f.vertexIndices.size] }
        }.toSet()
        assertEquals(true, edges.all { (a, b) -> (b to a) in edges })
    }

    @Test
    fun dissolvingTwoNeighbourFacesKeepsAnOrderedBorder() {
        val cube = Primitives.createCube()
        val result = ModelingOps.dissolveSelected(cube.copy(selectedFaces = setOf(0, 4)))
        assertEquals(5, result.faces.size)
        assertEquals(6, result.faces.last().vertexIndices.size)
    }
}
