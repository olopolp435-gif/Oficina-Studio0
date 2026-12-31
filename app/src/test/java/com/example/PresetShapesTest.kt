package com.example

import com.example.geometry.PrimitiveType
import com.example.geometry.Primitives
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetShapesTest {
    @Test
    fun presetShapesAreClosedAndFaceOutward() {
        for (type in listOf(PrimitiveType.CLAY_BALL, PrimitiveType.ROCK, PrimitiveType.TOP_HAT)) {
            val mesh = Primitives.create(type)
            val edges = mesh.faces.flatMap { f ->
                f.vertexIndices.indices.map { f.vertexIndices[it] to f.vertexIndices[(it + 1) % f.vertexIndices.size] }
            }.toSet()
            assertTrue("$type must be closed", edges.all { (a, b) -> (b to a) in edges })
            var volume = 0f
            for (f in mesh.faces) for (i in 1 until f.vertexIndices.size - 1) {
                val a = mesh.vertices[f.vertexIndices[0]]
                val b = mesh.vertices[f.vertexIndices[i]]
                val c = mesh.vertices[f.vertexIndices[i + 1]]
                volume += a.dot(b.cross(c))
            }
            assertTrue("$type must face outward", volume > 0f)
        }
    }
}
