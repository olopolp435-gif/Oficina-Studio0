package com.example

import com.example.geometry.Primitives
import com.example.modeling.MeshModifier
import com.example.modeling.ModifierStack
import com.example.modeling.ModifierType
import com.example.projects.F3DSerializer
import com.example.scene.SceneState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ModifierStackTest {
    @Test
    fun modifierPreviewDoesNotMutateSourceMesh() {
        val source = Primitives.createCube()
        val preview = ModifierStack.evaluate(
            source,
            listOf(MeshModifier(type = ModifierType.MIRROR, axis = 0))
        )

        assertEquals(8, source.vertexCount)
        assertEquals(6, source.faceCount)
        assertTrue(preview.vertexCount > source.vertexCount)
        assertTrue(preview.faceCount > source.faceCount)
    }

    @Test
    fun disabledModifierReturnsOriginalMesh() {
        val source = Primitives.createCube()
        val preview = ModifierStack.evaluate(
            source,
            listOf(MeshModifier(type = ModifierType.SUBSURF, enabled = false))
        )
        assertSame(source, preview)
    }

    @Test
    fun subdivisionSurfaceCreatesSmootherPreview() {
        val source = Primitives.createCube()
        val preview = ModifierStack.evaluate(
            source,
            listOf(MeshModifier(type = ModifierType.SUBSURF, levels = 1))
        )

        assertTrue(preview.faceCount > source.faceCount)
        assertTrue(preview.vertexCount > source.vertexCount)
        assertTrue(preview.smoothShading)
        assertEquals(6, source.faceCount)
    }

    @Test
    fun modifierParametersSurviveF3dSaveAndLoad() {
        val scene = SceneState.defaultScene()
        val cube = scene.activeObject!!
        val stack = listOf(
            MeshModifier(type = ModifierType.MIRROR, axis = 1),
            MeshModifier(type = ModifierType.SUBSURF, levels = 2),
            MeshModifier(type = ModifierType.SOLIDIFY, amount = 0.12f)
        )
        val updated = scene.copy(
            objects = scene.objects.map { if (it.id == cube.id) it.copy(modifiers = stack) else it }
        )

        val restored = F3DSerializer.decode(F3DSerializer.encode(updated))
        val restoredStack = restored.activeObject!!.modifiers

        assertEquals(stack.size, restoredStack.size)
        assertEquals(ModifierType.MIRROR, restoredStack[0].type)
        assertEquals(1, restoredStack[0].axis)
        assertEquals(2, restoredStack[1].levels)
        assertEquals(0.12f, restoredStack[2].amount, 0.0001f)
        assertNotEquals(cube.mesh!!.faceCount, restored.activeObject!!.evaluatedMesh!!.faceCount)
    }
}
