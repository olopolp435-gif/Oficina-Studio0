package com.example.scene

import com.example.animation.AnimationState
import com.example.core.Transform
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.PrimitiveType
import com.example.geometry.Primitives
import com.example.materials.MaterialData
import com.example.materials.MaterialLibrary
import com.example.modeling.MeshModifier
import com.example.modeling.ModifierStack
import java.util.UUID

enum class SceneObjectType(val label: String) {
    MESH("Malha"),
    LIGHT("Luz"),
    CAMERA("Câmera")
}

enum class LightType(val label: String) {
    DIRECTIONAL("Direcional"),
    POINT("Pontual"),
    AREA("Área"),
    AMBIENT("Ambiente")
}

data class LightData(
    val type: LightType = LightType.DIRECTIONAL,
    val colorArgb: Long = 0xFFFFF6E8L,
    val intensity: Float = 1.25f,
    val distance: Float = 12f,
    val castShadows: Boolean = true
) {
    val red: Float get() = ((colorArgb shr 16) and 0xFF) / 255f
    val green: Float get() = ((colorArgb shr 8) and 0xFF) / 255f
    val blue: Float get() = (colorArgb and 0xFF) / 255f
}

data class CameraData(
    val isOrthographic: Boolean = false,
    val fovDeg: Float = 45f,
    val focalLengthMm: Float = 35f,
    val orthoSize: Float = 4.5f,
    val nearPlane: Float = 0.1f,
    val farPlane: Float = 120f,
    val depthOfFieldEnabled: Boolean = false,
    val focusDistance: Float = 5.0f
)

data class SceneCollection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val visible: Boolean = true,
    val expanded: Boolean = true
)

data class SceneObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: SceneObjectType,
    val collectionId: String = "col_default",
    val transform: Transform = Transform(),
    val visible: Boolean = true,
    val locked: Boolean = false,
    val mesh: EditableMesh? = null,
    val materialId: String = MaterialLibrary.DEFAULT_ID,
    val lightData: LightData? = null,
    val cameraData: CameraData? = null,
    val modifiers: List<MeshModifier> = emptyList()
) {
    /** Evaluated preview mesh; the editable source mesh remains untouched until Apply. */
    private val evaluatedMeshDelegate = lazy {
        mesh?.let { ModifierStack.evaluate(it, modifiers) }
    }
    val evaluatedMesh: EditableMesh? get() = evaluatedMeshDelegate.value
}

data class SceneState(
    val projectId: String = UUID.randomUUID().toString(),
    val projectName: String = "Cena Sem Título",
    val collections: List<SceneCollection> = listOf(SceneCollection(id = "col_default", name = "Cena Principal")),
    val objects: List<SceneObject> = emptyList(),
    val materials: List<MaterialData> = MaterialLibrary.presets,
    val selectedObjectIds: Set<String> = emptySet(),
    val activeObjectId: String? = null,
    val activeCameraObjectId: String? = null,
    val animation: AnimationState = AnimationState(),
    val lastModifiedMs: Long = System.currentTimeMillis()
) {
    val activeObject: SceneObject?
        get() = objects.firstOrNull { it.id == activeObjectId }

    fun materialFor(obj: SceneObject): MaterialData =
        materials.firstOrNull { it.id == obj.materialId } ?: materials.firstOrNull() ?: MaterialLibrary.presets.first()

    fun isCollectionVisible(collectionId: String): Boolean =
        collections.firstOrNull { it.id == collectionId }?.visible ?: true

    fun totalPolygons(): Int = objects.filter { it.type == SceneObjectType.MESH }.sumOf { it.evaluatedMesh?.triangleCount ?: 0 }
    fun totalVertices(): Int = objects.filter { it.type == SceneObjectType.MESH }.sumOf { it.evaluatedMesh?.vertexCount ?: 0 }

    companion object {
        fun defaultScene(): SceneState {
            val cubeId = "obj_cube_default"
            val lightId = "obj_light_default"
            val camId = "obj_camera_default"
            val defaultCube = SceneObject(
                id = cubeId,
                name = "Cube",
                type = SceneObjectType.MESH,
                collectionId = "col_default",
                transform = Transform(position = Vec3(0f, 0f, 0f)),
                mesh = Primitives.create(PrimitiveType.CUBE),
                materialId = MaterialLibrary.DEFAULT_ID
            )
            val keyLight = SceneObject(
                id = lightId,
                name = "Light",
                type = SceneObjectType.LIGHT,
                collectionId = "col_default",
                transform = Transform(position = Vec3(4.5f, 6.2f, 4.8f), rotationDeg = Vec3(-35f, 38f, 0f)),
                lightData = LightData(type = LightType.DIRECTIONAL, colorArgb = 0xFFFFF8EEL, intensity = 1.35f)
            )
            val mainCamera = SceneObject(
                id = camId,
                name = "Camera",
                type = SceneObjectType.CAMERA,
                collectionId = "col_default",
                transform = Transform(position = Vec3(4.2f, 3.0f, 4.8f), rotationDeg = Vec3(-22f, 40f, 0f)),
                cameraData = CameraData(isOrthographic = false, fovDeg = 42f, focalLengthMm = 38f)
            )
            return SceneState(
                projectName = "Cube Scene",
                objects = listOf(defaultCube, keyLight, mainCamera),
                selectedObjectIds = setOf(cubeId),
                activeObjectId = cubeId,
                activeCameraObjectId = camId
            )
        }
    }
}
