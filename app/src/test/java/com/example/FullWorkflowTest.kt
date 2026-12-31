package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.TransformAxis
import com.example.core.TransformTool
import com.example.core.Vec3
import com.example.editor.EditorViewModel
import com.example.geometry.PrimitiveType
import com.example.projects.ForgeDatabase
import com.example.projects.ProjectRepository
import com.example.scene.SceneObjectType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Mandatory 10-step real workflow test:
 * 1. Open app
 * 2. Create a cube
 * 3. Select the cube
 * 4. Move it (via camera-projected gizmo drag AND transform update)
 * 5. Rotate it
 * 6. Scale it
 * 7. Duplicate it
 * 8. Delete one copy
 * 9. Save the scene into real Room database (.f3d schema)
 * 10. Reopen project from Room database and verify exact geometry & transform state
 */
@RunWith(RobolectricTestRunner::class)
class FullWorkflowTest {

    private lateinit var app: Application
    private lateinit var db: ForgeDatabase
    private lateinit var repo: ProjectRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, ForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ProjectRepository(db.projectDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun mandatoryTenStepModelingAndPersistenceFlow() = runBlocking {
        // 1. Open app
        val vm = EditorViewModel(app)
        val initialCount = vm.uiState.value.scene.objects.size
        assertTrue("App should launch with default scene", initialCount >= 3)

        // 2. Create a cube (plus verify sphere, cylinder, plane creation)
        vm.addPrimitive(PrimitiveType.CUBE)
        vm.addPrimitive(PrimitiveType.UV_SPHERE)
        vm.addPrimitive(PrimitiveType.CYLINDER)
        vm.addPrimitive(PrimitiveType.PLANE)
        assertEquals(initialCount + 4, vm.uiState.value.scene.objects.size)

        // Pick the newly created cube
        val newCube = vm.uiState.value.scene.objects.first { it.name.startsWith("Cubo") }
        assertNotNull(newCube.mesh)
        assertEquals(8, newCube.mesh!!.vertexCount)
        assertEquals(6, newCube.mesh!!.faceCount)

        // 3. Select the cube
        vm.selectObject(newCube.id)
        assertEquals(newCube.id, vm.uiState.value.scene.activeObjectId)

        // Verify camera orbit & zoom modify real camera state
        val startYaw = vm.uiState.value.camera.yawDeg
        val startDist = vm.uiState.value.camera.distance
        vm.orbitCamera(dx = 40f, dy = -15f)
        vm.zoomCamera(scaleFactor = 1.25f)
        assertTrue("Camera yaw must update on orbit", vm.uiState.value.camera.yawDeg != startYaw)
        assertTrue("Camera distance must decrease on zoom-in", vm.uiState.value.camera.distance < startDist)

        // 4. Move it via real camera-projected gizmo drag
        vm.setActiveTool(TransformTool.MOVE)
        val beforePos = vm.uiState.value.scene.activeObject!!.transform.position
        vm.onGizmoDragStart()
        vm.onGizmoDrag(TransformAxis.X, dx = 80f, dy = 0f, w = 1000, h = 600)
        vm.onGizmoDragEnd()
        val afterPos = vm.uiState.value.scene.activeObject!!.transform.position
        assertTrue("Moving cube along X must change position.x", afterPos.x != beforePos.x)

        // Also test exact numeric position update
        vm.updateActiveTransform { it.copy(position = Vec3(2.5f, 1.0f, -1.5f)) }
        assertEquals(2.5f, vm.uiState.value.scene.activeObject!!.transform.position.x, 0.001f)

        // 5. Rotate it
        vm.setActiveTool(TransformTool.ROTATE)
        vm.onGizmoDragStart()
        vm.onGizmoDrag(TransformAxis.Y, dx = 50f, dy = 0f, w = 1000, h = 600)
        vm.onGizmoDragEnd()
        assertTrue(
            "Rotating cube must change rotationDeg.y",
            vm.uiState.value.scene.activeObject!!.transform.rotationDeg.y != 0f
        )
        vm.updateActiveTransform { it.copy(rotationDeg = Vec3(0f, 45f, 15f)) }

        // 6. Scale it
        vm.setActiveTool(TransformTool.SCALE)
        vm.onGizmoDragStart()
        vm.onGizmoDrag(TransformAxis.Y, dx = 0f, dy = -60f, w = 1000, h = 600)
        vm.onGizmoDragEnd()
        assertTrue(
            "Scaling cube must change scale.y",
            vm.uiState.value.scene.activeObject!!.transform.scale.y != 1f
        )
        vm.updateActiveTransform { it.copy(scale = Vec3(1.5f, 2.0f, 0.75f)) }

        // Verify Undo & Redo work cleanly
        vm.undo()
        assertTrue("Undo should revert last transform", vm.uiState.value.scene.activeObject!!.transform.scale.x != 1.5f)
        vm.redo()
        assertEquals(1.5f, vm.uiState.value.scene.activeObject!!.transform.scale.x, 0.001f)

        // 7. Duplicate it
        val countBeforeDup = vm.uiState.value.scene.objects.size
        val targetId = vm.uiState.value.scene.activeObjectId!!
        vm.duplicateObject(targetId)
        assertEquals(countBeforeDup + 1, vm.uiState.value.scene.objects.size)
        val duplicateObj = vm.uiState.value.scene.activeObject!!
        assertTrue("Duplicate must have its own unique ID", duplicateObj.id != targetId)
        assertEquals(8, duplicateObj.mesh!!.vertexCount)

        // 8. Delete one copy (keep the transformed original!)
        vm.deleteObject(duplicateObj.id)
        assertEquals(countBeforeDup, vm.uiState.value.scene.objects.size)
        val remaining = vm.uiState.value.scene.objects.first { it.id == targetId }
        assertEquals(2.5f, remaining.transform.position.x, 0.001f)

        // 9. Save the scene to Room database
        val savedEntity = repo.saveProject(vm.uiState.value.scene)
        assertEquals(vm.uiState.value.scene.projectId, savedEntity.id)
        assertEquals(vm.uiState.value.scene.objects.size, savedEntity.objectCount)

        // 10. Simulate closing and reopening the project from Room DB
        val reopened = repo.openProject(savedEntity.id)
        assertNotNull("Reopened project must not be null", reopened)
        assertEquals(vm.uiState.value.scene.objects.size, reopened!!.objects.size)
        val reopenedCube = reopened.objects.firstOrNull { it.id == targetId }
        assertNotNull("Transformed cube must persist across save/reopen", reopenedCube)
        assertEquals(SceneObjectType.MESH, reopenedCube!!.type)
        assertEquals(8, reopenedCube.mesh!!.vertexCount)
        assertEquals(6, reopenedCube.mesh!!.faceCount)
        assertEquals(2.5f, reopenedCube.transform.position.x, 0.001f)
        assertEquals(45f, reopenedCube.transform.rotationDeg.y, 0.001f)
        assertEquals(1.5f, reopenedCube.transform.scale.x, 0.001f)
        assertEquals(2.0f, reopenedCube.transform.scale.y, 0.001f)
    }
}
