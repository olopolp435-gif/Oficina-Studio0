package com.example

import com.example.geometry.Primitives
import com.example.modeling.Modificadores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModificadoresTest {
    @Test
    fun modificadoresAlteramAMalha() {
        val plane = Primitives.createPlane(2f, 4)
        assertEquals(16 * 2 + 16, Modificadores.solidify(plane).faceCount)
        assertEquals(plane.faceCount * 3, Modificadores.array(plane, 3).faceCount)
        assertEquals(plane.faceCount, Modificadores.mirror(plane, 1).faceCount) // plane already lies on the Y mirror seam
        val dense = Primitives.createPlane(2f, 64)
        assertTrue(Modificadores.decimate(dense, 16).triangleCount < dense.triangleCount)
    }
}
