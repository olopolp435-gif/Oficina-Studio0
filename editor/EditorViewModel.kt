package com.example.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.animation.InterpolationType
import com.example.animation.Keyframe
import com.example.animation.KeyframeProperty
import com.example.animation.ObjectAnimationTrack
import com.example.core.CameraViewPreset
import com.example.core.CommandHistory
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.EditorSettings
import com.example.core.GizmoHandle
import com.example.core.GizmoMath
import com.example.core.GizmoMode
import com.example.core.HistoryEntry
import com.example.core.LeftRailSection
import com.example.core.MatcapPreset
import com.example.core.Quat
import com.example.core.ShadingMode
import com.example.core.Transform
import com.example.core.TransformAxis
import com.example.core.TransformTool
import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.PrimitiveParams
import com.example.geometry.PrimitiveType
import com.example.geometry.Primitives
import com.example.importexport.ExportFormat
import com.example.importexport.MeshIO
import com.example.materials.MaterialData
import com.example.materials.ProceduralTextureType
import com.example.mcp.McpController
import com.example.mcp.McpEditorBridge
import com.example.mcp.McpServerState
import com.example.modeling.ModelingOps
import com.example.modeling.ModelingTool
import com.example.modeling.MeshModifier
import com.example.modeling.ModifierType
import com.example.projects.F3DSerializer
import com.example.projects.ForgeDatabase
import com.example.projects.ProjectEntity
import com.example.projects.ProjectRepository
import com.example.render.OrbitCameraState
import com.example.scene.CameraData
import com.example.scene.LightData
import com.example.scene.LightType
import com.example.scene.SceneCollection
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import com.example.sculpt.SculptBrush
import com.example.sculpt.SculptEngine
import com.example.sculpt.SculptSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.round

import com.example.core.PropertiesCategory
import com.example.core.TransformOrientation
import com.example.core.TransformPivot

data class CompositingConfig(
    val exposure: Float = 0f,       // -2f .. +2f
    val contrast: Float = 1f,       // 0.5f .. 2f
    val saturation: Float = 1f,     // 0f .. 2f
    val bloom: Float = 0f,          // 0f .. 1f
    val vignette: Float = 0.15f,    // 0f .. 1f
    val colorBalanceR: Float = 1f,
    val colorBalanceG: Float = 1f,
    val colorBalanceB: Float = 1f,
    val enabled: Boolean = true
)

enum class UvUnwrapMode(val label: String) {
    BOX("Projeção em Caixa"),
    PLANAR_Y("Planar (Topo)"),
    PLANAR_Z("Planar (Frontal)"),
    CYLINDRICAL("Cilíndrica"),
    RESET("Reiniciar UV")
}

enum class ProjectTemplate(
    val title: String,
    val subtitle: String,
    val targetScreen: EditorScreen
) {
    DEFAULT_CUBE(
        title = "Cena Padrão",
        subtitle = "Cubo, luz direcional e câmera pronta",
        targetScreen = EditorScreen.LAYOUT
    ),
    SCULPT_SPHERE(
        title = "Escultura",
        subtitle = "Esfera subdividida em argila cinza",
        targetScreen = EditorScreen.SCULPT
    ),
    RENDER_STUDIO(
        title = "Estúdio de Render",
        subtitle = "Plano de base, esferas e luz dupla",
        targetScreen = EditorScreen.RENDER
    ),
    ROBLOX_ANIMATION(
        title = "Personagem R6",
        subtitle = "Rig articulado pronto para animar",
        targetScreen = EditorScreen.ANIMATION
    )
}

data class RenderConfig(
    val width: Int = 1280,
    val height: Int = 720,
    val qualityLabel: String = "Alta",
    val includeShadows: Boolean = true,
    val includeLighting: Boolean = true,
    val cameraId: String? = null
)

data class LastModelingOp(
    val objectId: String,
    val tool: ModelingTool,
    val baseMesh: com.example.geometry.EditableMesh,
    val extrudeAmount: Float = 0.45f,
    val insetFactor: Float = 0.28f,
    val insetDepth: Float = 0f,
    val bevelAmount: Float = 0.16f,
    val bevelSegments: Int = 1,
    val loopCutAxis: Int = 1,
    val loopCutCount: Int = 1
)

data class EditorUiState(
    val scene: SceneState = SceneState.defaultScene(),
    val camera: OrbitCameraState = OrbitCameraState(),
    val activeScreen: EditorScreen = EditorScreen.LAYOUT,
    val activeTool: TransformTool = TransformTool.SELECT,
    val editMode: EditMode = EditMode.OBJECT,
    val activeLeftSection: LeftRailSection = LeftRailSection.MODELING,
    val activePropertiesCategory: PropertiesCategory = PropertiesCategory.TRANSFORM,
    val settings: EditorSettings = EditorSettings(),
    val sculptSettings: SculptSettings = SculptSettings(),
    val renderConfig: RenderConfig = RenderConfig(),
    val compositingConfig: CompositingConfig = CompositingConfig(),
    val cursor3D: Vec3 = Vec3.ZERO,
    val panMode: Boolean = false,
    val showLeftToolRail: Boolean = true,
    val lastRenderBitmap: Bitmap? = null,
    val isRendering: Boolean = false,
    val showHierarchyPanel: Boolean = true,
    val showPropertiesPanel: Boolean = true,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoHistory: List<HistoryEntry<SceneState>> = emptyList(),
    val selectedMaterialId: String? = null,
    val statusMessage: String? = null,
    val isBusy: Boolean = false,
    val recoveryAvailable: Boolean = false,
    val lastModelingOp: LastModelingOp? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(ForgeDatabase.getInstance(application).projectDao())
    private val history = CommandHistory<SceneState>(maxEntries = 45)

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val savedProjects: StateFlow<List<ProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var playbackJob: Job? = null
    private var sculptStrokePushed = false
    private var gizmoDragPushed = false
    private var gizmoSession: GizmoDragSession? = null
    private var lastSculptHitLocal: Vec3? = null
    private var grab: GrabStroke? = null

    private data class GizmoDragSession(
        val objectId: String,
        val handle: GizmoHandle,
        val startTransform: Transform,
        val startMesh: com.example.geometry.EditableMesh?,
        val pivotWorld: Vec3,
        val axisDirWorld: Vec3,
        val editTargetVerts: Set<Int>,
        var cumulativeMove: Float = 0f,
        var cumulativeAngleDeg: Float = 0f,
        var cumulativeScale: Float = 0f
    )

    private class CutStroke(val x0: Float, val y0: Float, var x1: Float, var y1: Float, var w: Int, var h: Int)
    private var cut: CutStroke? = null

    private fun applyCut(c: CutStroke) {
        if (kotlin.math.hypot(c.x1 - c.x0, c.y1 - c.y0) < 30f) return
        val state = _uiState.value
        val active = state.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val inv = active.transform.toMatrix().inverted() ?: return
        val r0 = state.camera.screenPointToRay(c.x0, c.y0, c.w, c.h)
        val r1 = state.camera.screenPointToRay(c.x1, c.y1, c.w, c.h)
        val origin = inv.transformPoint(r0.origin)
        val a = inv.transformPoint(r0.origin + r0.direction) - origin
        val b = inv.transformPoint(r0.origin + r1.direction) - origin
        val next = ModelingOps.cutByPlane(mesh, origin, a.cross(b))
        if (next === mesh) return
        history.push("Cortar", state.scene)
        sculptStrokePushed = true
        updateSceneSilently { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = next) else it })
        }
    }

    /** Vertices captured when the finger first touches the mesh (Blender-like Grab). */
    private class GrabStroke(
        val objectId: String,
        val base: com.example.geometry.EditableMesh,
        val start: Vec3,
        val planeNormal: Vec3,
        val weights: FloatArray,
        val mirrorWeights: FloatArray
    )

    private fun grabStroke(sx: Float, sy: Float, w: Int, h: Int, isFirst: Boolean, pressure: Float) {
        val state = _uiState.value
        val active = state.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val ray = state.camera.screenPointToRay(sx, sy, w, h)
        val model = active.transform.toMatrix()
        val inv = model.inverted() ?: return
        val settings = state.sculptSettings

        if (isFirst || grab?.objectId != active.id) {
            val hit = mesh.raycast(ray, model) ?: return
            val center = inv.transformPoint(hit.third)
            val radius = settings.radius.coerceAtLeast(0.08f)
            val strength = if (settings.useTouchPressure) pressure.coerceIn(0.6f, 1.2f) else 1f
            fun weightsAround(c: Vec3) = FloatArray(mesh.vertices.size) { i ->
                val t = mesh.vertices[i].distanceTo(c) / radius
                if (t >= 1f) 0f else {
                    val falloff = (1f - t * t) * (1f - t * t)
                    falloff * strength.coerceAtMost(1f) * (1f - mesh.vertexMasks.getOrElse(i) { 0f }).coerceIn(0f, 1f)
                }
            }
            history.push("Esculpir (${settings.activeBrush.label})", state.scene)
            sculptStrokePushed = true
            grab = GrabStroke(
                active.id, mesh, hit.third, ray.direction.normalized(),
                weightsAround(center),
                if (settings.symmetryX) weightsAround(Vec3(-center.x, center.y, center.z)) else FloatArray(mesh.vertices.size)
            )
            return
        }

        val g = grab ?: return
        val denom = ray.direction.dot(g.planeNormal)
        if (kotlin.math.abs(denom) < 1e-5f) return
        val target = ray.pointAt((g.start - ray.origin).dot(g.planeNormal) / denom)
        val delta = inv.transformPoint(target) - inv.transformPoint(g.start)
        val mirrored = Vec3(-delta.x, delta.y, delta.z)
        val verts = g.base.vertices.mapIndexed { i, p ->
            val a = g.weights[i]
            val b = g.mirrorWeights[i]
            if (a + b <= 0f) p
            else p + (delta * a + mirrored * b) * (kotlin.math.max(a, b) / (a + b))
        }
        val next = g.base.withVersionBump(vertices = verts, smoothShading = true)
        updateSceneSilently { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == g.objectId) it.copy(mesh = next) else it })
        }
    }
    private var viewportCaptureProvider: (suspend () -> ByteArray?)? = null

    fun attachViewportCapture(provider: (suspend () -> ByteArray?)?) {
        viewportCaptureProvider = provider
    }

    val mcpController: McpController = McpController(
        context = application.applicationContext,
        bridge = object : McpEditorBridge {
            override fun currentState(): EditorUiState = _uiState.value
            override fun savedProjectsSnapshot(): List<ProjectEntity> = savedProjects.value
            override fun updateSceneCommit(label: String, transform: (SceneState) -> SceneState) = commitScene(label, transform)
            override fun updateSettings(transform: (EditorSettings) -> EditorSettings) = this@EditorViewModel.updateSettings(transform)
            override fun navigateTo(screen: EditorScreen) = this@EditorViewModel.navigateTo(screen)
            override fun setEditMode(mode: EditMode) = this@EditorViewModel.setEditMode(mode)
            override fun setActiveTool(tool: TransformTool) = this@EditorViewModel.setActiveTool(tool)
            override fun toggleHierarchyPanel(show: Boolean?) = this@EditorViewModel.toggleHierarchyPanel(show)
            override fun togglePropertiesPanel(show: Boolean?) = this@EditorViewModel.togglePropertiesPanel(show)
            override fun setCameraPreset(preset: CameraViewPreset) = this@EditorViewModel.setCameraPreset(preset)
            override fun orbitDirect(yawDeg: Float?, pitchDeg: Float?, distance: Float?) {
                _uiState.update { s ->
                    s.copy(
                        camera = s.camera.copy(
                            yawDeg = yawDeg ?: s.camera.yawDeg,
                            pitchDeg = (pitchDeg ?: s.camera.pitchDeg).coerceIn(-87f, 87f),
                            distance = (distance ?: s.camera.distance).coerceIn(1.2f, 45f)
                        )
                    )
                }
            }
            override fun frameSelectedObject() = this@EditorViewModel.frameSelectedObject()
            override fun addCamera() = this@EditorViewModel.addCamera()
            override fun undo(): Boolean {
                val had = history.canUndo
                if (had) this@EditorViewModel.undo()
                return had
            }
            override fun redo(): Boolean {
                val had = history.canRedo
                if (had) this@EditorViewModel.redo()
                return had
            }
            override fun setAnimationFps(fps: Int) = this@EditorViewModel.setAnimationFps(fps)
            override fun setAnimationEndFrame(endFrame: Int) = this@EditorViewModel.setAnimationEndFrame(endFrame)
            override fun setAnimationFrame(frame: Int) = this@EditorViewModel.setAnimationFrame(frame)
            override fun togglePlayback(forcePlay: Boolean?) {
                val currently = _uiState.value.scene.animation.isPlaying
                if (forcePlay == null || forcePlay != currently) this@EditorViewModel.togglePlayback()
            }
            override fun addKeyframeFor(objectId: String, frame: Int, property: KeyframeProperty, interpolation: InterpolationType): Boolean {
                val obj = _uiState.value.scene.objects.firstOrNull { it.id == objectId } ?: return false
                val value = when (property) {
                    KeyframeProperty.POSITION -> obj.transform.position
                    KeyframeProperty.ROTATION -> obj.transform.rotationDeg
                    KeyframeProperty.SCALE -> obj.transform.scale
                }
                val kf = Keyframe(
                    id = UUID.randomUUID().toString(),
                    frame = frame,
                    property = property,
                    value = value,
                    interpolation = interpolation
                )
                commitScene("MCP Keyframe ${property.label} (Q$frame)") { sc ->
                    val oldTrack = sc.animation.tracks[objectId] ?: ObjectAnimationTrack(objectId)
                    val filtered = oldTrack.keyframes.filterNot { it.frame == frame && it.property == property }
                    val nextTracks = sc.animation.tracks.toMutableMap().apply {
                        put(objectId, oldTrack.copy(keyframes = (filtered + kf).sortedBy { it.frame }))
                    }
                    sc.copy(animation = sc.animation.copy(tracks = nextTracks))
                }
                return true
            }
            override fun deleteKeyframe(objectId: String, keyframeId: String) = this@EditorViewModel.deleteKeyframe(objectId, keyframeId)
            override suspend fun saveProject(saveAsName: String?): String = withContext(Dispatchers.IO) {
                if (!saveAsName.isNullOrBlank()) {
                    val saved = repository.saveAsNew(_uiState.value.scene, saveAsName)
                    _uiState.update { it.copy(scene = saved) }
                    saved.projectId
                } else {
                    repository.saveProject(_uiState.value.scene).id
                }
            }
            override suspend fun openProject(id: String): SceneState? = withContext(Dispatchers.IO) {
                val loaded = repository.openProject(id) ?: return@withContext null
                history.clear()
                _uiState.update { it.copy(scene = loaded, canUndo = false, canRedo = false, undoHistory = emptyList()) }
                loaded
            }
            override suspend fun deleteProject(id: String) {
                withContext(Dispatchers.IO) { repository.deleteProject(id) }
            }
            override suspend fun captureViewportPng(): ByteArray? = viewportCaptureProvider?.invoke()
            override fun updateRenderConfig(width: Int?, height: Int?, quality: String?) {
                _uiState.update { st ->
                    st.copy(
                        renderConfig = st.renderConfig.copy(
                            width = width ?: st.renderConfig.width,
                            height = height ?: st.renderConfig.height,
                            qualityLabel = quality ?: st.renderConfig.qualityLabel
                        )
                    )
                }
            }
            override fun showToast(message: String) = showStatus(message)
        }
    )

    val mcpState: StateFlow<McpServerState> = mcpController.state

    init {
        viewModelScope.launch {
            val autosave = repository.loadAutosave()
            if (autosave != null && autosave.objects.isNotEmpty()) {
                _uiState.update { it.copy(recoveryAvailable = true) }
            }
        }
        startAutosaveLoop()
    }

    private fun startAutosaveLoop() {
        viewModelScope.launch {
            while (true) {
                val intervalMs = (_uiState.value.settings.autoSaveIntervalSec.coerceAtLeast(10)) * 1000L
                delay(intervalMs)
                if (_uiState.value.settings.autoSaveEnabled) {
                    withContext(Dispatchers.IO) {
                        runCatching { repository.saveAutosave(_uiState.value.scene) }
                    }
                }
            }
        }
    }

    private fun commitScene(label: String, transform: (SceneState) -> SceneState) {
        val current = _uiState.value.scene
        history.push(label, current)
        val next = transform(current).copy(lastModifiedMs = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                scene = next,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                undoHistory = history.undoEntries
            )
        }
    }

    private fun updateSceneSilently(transform: (SceneState) -> SceneState) {
        _uiState.update { it.copy(scene = transform(it.scene)) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showStatus(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    // ---- Undo / Redo / History ----
    fun undo() {
        val res = history.undo(_uiState.value.scene) ?: return
        _uiState.update {
            it.copy(
                scene = res.second,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                undoHistory = history.undoEntries,
                statusMessage = "Desfeito: ${res.first}"
            )
        }
    }

    fun redo() {
        val res = history.redo(_uiState.value.scene) ?: return
        _uiState.update {
            it.copy(
                scene = res.second,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                undoHistory = history.undoEntries,
                statusMessage = "Refeito: ${res.first}"
            )
        }
    }

    fun restoreHistoryEntry(entry: HistoryEntry<SceneState>) {
        commitScene("Restaurar: ${entry.label}") { entry.snapshot }
        showStatus("Estado restaurado")
    }

    // ---- Navigation / Panels / Tools ----
    fun navigateTo(screen: EditorScreen) {
        _uiState.update { state ->
            val rail = when (screen) {
                EditorScreen.LAYOUT, EditorScreen.MODELING -> LeftRailSection.MODELING
                EditorScreen.SCULPT -> LeftRailSection.SCULPT
                EditorScreen.UV_EDITING, EditorScreen.MATERIALS, EditorScreen.SHADING -> LeftRailSection.TEXTURE
                EditorScreen.RENDER, EditorScreen.COMPOSITING -> LeftRailSection.CAMERA
                EditorScreen.ANIMATION -> state.activeLeftSection
            }
            val nextSettings = if (screen == EditorScreen.SCULPT && state.settings.shadingMode == ShadingMode.MATERIAL) {
                state.settings.copy(shadingMode = ShadingMode.CLAY)
            } else {
                state.settings
            }
            state.copy(
                activeScreen = screen,
                activeLeftSection = rail,
                settings = nextSettings,
                selectedMaterialId = state.scene.activeObject?.materialId ?: state.scene.materials.firstOrNull()?.id
            )
        }
    }

    fun setActiveTool(tool: TransformTool) {
        _uiState.update { it.copy(activeTool = tool, panMode = false) }
    }

    fun togglePanMode(force: Boolean? = null) {
        _uiState.update { it.copy(panMode = force ?: !it.panMode) }
    }

    fun toggleLeftToolRail(show: Boolean? = null) {
        _uiState.update { it.copy(showLeftToolRail = show ?: !it.showLeftToolRail) }
    }

    fun setPropertiesCategory(category: PropertiesCategory) {
        _uiState.update { it.copy(activePropertiesCategory = category, showPropertiesPanel = true) }
    }

    fun setCursor3D(pos: Vec3) {
        _uiState.update { it.copy(cursor3D = pos) }
    }

    fun resetCursor3D() {
        _uiState.update { it.copy(cursor3D = Vec3.ZERO, statusMessage = "Cursor 3D redefinido na origem") }
    }

    fun toggleOrthoPerspective() {
        _uiState.update { s ->
            val nextOrtho = !s.camera.isOrthographic
            val preset = if (nextOrtho) CameraViewPreset.ORTHOGRAPHIC else CameraViewPreset.PERSPECTIVE
            s.copy(camera = s.camera.copy(isOrthographic = nextOrtho, activePreset = preset))
        }
    }

    fun setTransformOrientation(orientation: TransformOrientation) {
        updateSettings { it.copy(transformOrientation = orientation) }
    }

    fun setTransformPivot(pivot: TransformPivot) {
        updateSettings { it.copy(transformPivot = pivot) }
    }

    fun setEditMode(mode: EditMode) {
        _uiState.update { it.copy(editMode = mode) }
        if (mode != EditMode.OBJECT) {
            showStatus("${mode.label}: toque nos elementos da malha")
        }
    }

    fun setLeftRailSection(section: LeftRailSection) {
        _uiState.update { it.copy(activeLeftSection = section) }
        when (section) {
            LeftRailSection.MODELING -> navigateTo(EditorScreen.MODELING)
            LeftRailSection.SCULPT -> navigateTo(EditorScreen.SCULPT)
            LeftRailSection.TEXTURE -> navigateTo(EditorScreen.MATERIALS)
            LeftRailSection.LIGHTING -> {
                val light = _uiState.value.scene.objects.firstOrNull { it.type == SceneObjectType.LIGHT }
                if (light != null) selectObject(light.id)
                _uiState.update { it.copy(activeScreen = EditorScreen.MODELING, showPropertiesPanel = true) }
            }
            LeftRailSection.CAMERA -> {
                val cam = _uiState.value.scene.objects.firstOrNull { it.type == SceneObjectType.CAMERA }
                if (cam != null) selectObject(cam.id)
                _uiState.update { it.copy(activeScreen = EditorScreen.MODELING, showPropertiesPanel = true) }
            }
            LeftRailSection.ADD -> {}
        }
    }

    fun toggleHierarchyPanel(show: Boolean? = null) {
        _uiState.update { it.copy(showHierarchyPanel = show ?: !it.showHierarchyPanel) }
    }

    fun togglePropertiesPanel(show: Boolean? = null) {
        _uiState.update { it.copy(showPropertiesPanel = show ?: !it.showPropertiesPanel) }
    }

    fun updateSettings(transform: (EditorSettings) -> EditorSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
    }

    fun setShadingMode(mode: ShadingMode) {
        _uiState.update { it.copy(settings = it.settings.copy(shadingMode = mode)) }
    }

    fun setMatcapPreset(preset: MatcapPreset) {
        _uiState.update { it.copy(settings = it.settings.copy(shadingMode = ShadingMode.MATCAP, matcapPreset = preset)) }
    }

    // ---- Camera Controls ----
    fun orbitCamera(dx: Float, dy: Float) {
        _uiState.update { s ->
            val nextYaw = (s.camera.yawDeg - dx * 0.35f) % 360f
            val nextPitch = (s.camera.pitchDeg + dy * 0.32f).coerceIn(-87f, 87f)
            s.copy(camera = s.camera.copy(yawDeg = nextYaw, pitchDeg = nextPitch))
        }
    }

    fun panCamera(dx: Float, dy: Float) {
        _uiState.update { s -> s.copy(camera = s.camera.panByScreenDelta(dx, dy)) }
    }

    fun zoomCamera(scaleFactor: Float) {
        if (scaleFactor <= 0.05f) return
        _uiState.update { s ->
            val dist = (s.camera.distance / scaleFactor).coerceIn(1.2f, 45f)
            s.copy(camera = s.camera.copy(distance = dist))
        }
    }

    fun setCameraPreset(preset: CameraViewPreset) {
        if (preset == CameraViewPreset.SCENE_CAMERA) {
            val camObj = _uiState.value.scene.objects.firstOrNull { it.id == _uiState.value.scene.activeCameraObjectId }
                ?: _uiState.value.scene.objects.firstOrNull { it.type == SceneObjectType.CAMERA }
            if (camObj != null) {
                val p = camObj.transform.position
                val cd = camObj.cameraData ?: CameraData()
                _uiState.update {
                    it.copy(
                        camera = it.camera.copy(
                            yawDeg = camObj.transform.rotationDeg.y + 180f,
                            pitchDeg = -camObj.transform.rotationDeg.x,
                            distance = p.length().coerceIn(2f, 20f),
                            target = Vec3(0f, 0.8f, 0f),
                            isOrthographic = cd.isOrthographic,
                            fovDeg = cd.fovDeg,
                            orthoSize = cd.orthoSize,
                            activePreset = preset
                        )
                    )
                }
                return
            }
        }
        _uiState.update { it.copy(camera = it.camera.withPreset(preset)) }
    }

    fun frameSelectedObject() {
        val obj = _uiState.value.scene.activeObject ?: return
        val evaluated = obj.evaluatedMesh
        val center = if (evaluated != null) {
            obj.transform.toMatrix().transformPoint(evaluated.computeCenter())
        } else obj.transform.position
        val radius = evaluated?.computeBoundingRadius()?.coerceAtLeast(0.8f) ?: 1.2f
        _uiState.update {
            it.copy(camera = it.camera.copy(target = center, distance = (radius * 3.8f).coerceIn(2.0f, 28f)))
        }
        showStatus("Enquadrado: ${obj.name}")
    }

    // ---- Viewport Raycast Selection ----
    fun onViewportTap(sx: Float, sy: Float, width: Int, height: Int) {
        val state = _uiState.value
        val ray = state.camera.screenPointToRay(sx, sy, width, height)
        val scene = state.scene

        // 3D Cursor tool places cursor on object hit or XZ ground plane (Y=0)
        if (state.activeTool == TransformTool.CURSOR) {
            var hitPoint: Vec3? = null
            var bestDist = Float.MAX_VALUE
            for (obj in scene.objects) {
                if (!obj.visible || !scene.isCollectionVisible(obj.collectionId)) continue
                val hit = obj.evaluatedMesh?.raycast(ray, obj.transform.toMatrix())
                if (hit != null && hit.first < bestDist) {
                    bestDist = hit.first
                    hitPoint = hit.third
                }
            }
            if (hitPoint == null && kotlin.math.abs(ray.direction.y) > 1e-4f) {
                val t = -ray.origin.y / ray.direction.y
                if (t > 0f && t < 80f) {
                    hitPoint = ray.pointAt(t)
                }
            }
            if (hitPoint != null) {
                setCursor3D(hitPoint)
                showStatus("Cursor 3D posicionado")
            }
            return
        }

        if (state.editMode != EditMode.OBJECT) {
            val active = scene.activeObject
            val mesh = active?.mesh
            if (active != null && mesh != null) {
                val model = active.transform.toMatrix()
                when (state.editMode) {
                    EditMode.VERTEX -> {
                        val vIdx = mesh.hitVertex(ray, model, 0.35f)
                        if (vIdx != null) {
                            val nextSel = if (vIdx in mesh.selectedVertices) mesh.selectedVertices - vIdx else mesh.selectedVertices + vIdx
                            updateSceneSilently { sc ->
                                sc.copy(objects = sc.objects.map {
                                    if (it.id == active.id) it.copy(mesh = mesh.withVersionBump(selectedVertices = nextSel)) else it
                                })
                            }
                        }
                    }
                    EditMode.EDGE -> {
                        val edge = mesh.hitEdge(ray, model, 0.32f)
                        if (edge != null) {
                            val nextSel = if (edge in mesh.selectedEdges) mesh.selectedEdges - edge else mesh.selectedEdges + edge
                            updateSceneSilently { sc ->
                                sc.copy(objects = sc.objects.map {
                                    if (it.id == active.id) it.copy(mesh = mesh.withVersionBump(selectedEdges = nextSel)) else it
                                })
                            }
                        }
                    }
                    EditMode.FACE -> {
                        val hit = mesh.raycast(ray, model)
                        if (hit != null) {
                            val fi = hit.second
                            val nextSel = if (fi in mesh.selectedFaces) mesh.selectedFaces - fi else mesh.selectedFaces + fi
                            updateSceneSilently { sc ->
                                sc.copy(objects = sc.objects.map {
                                    if (it.id == active.id) it.copy(mesh = mesh.withVersionBump(selectedFaces = nextSel)) else it
                                })
                            }
                        }
                    }
                    EditMode.OBJECT -> {}
                }
                return
            }
        }

        // Object Mode raycast (meshes first, then light/camera helper spheres)
        var bestId: String? = null
        var bestDist = Float.MAX_VALUE
        for (obj in scene.objects) {
            if (!obj.visible || obj.locked || !scene.isCollectionVisible(obj.collectionId)) continue
            if (obj.type == SceneObjectType.MESH && obj.evaluatedMesh != null) {
                val hit = obj.evaluatedMesh?.raycast(ray, obj.transform.toMatrix())
                if (hit != null && hit.first < bestDist) {
                    bestDist = hit.first
                    bestId = obj.id
                }
            } else {
                val d = com.example.core.GeometryMath.pointToRayDistance(obj.transform.position, ray)
                if (d < 0.45f) {
                    val camDist = obj.transform.position.distanceTo(ray.origin)
                    if (camDist < bestDist) {
                        bestDist = camDist
                        bestId = obj.id
                    }
                }
            }
        }
        if (bestId != null) {
            selectObject(bestId, multi = false)
        }
    }

    // ---- Gizmo Dragging (Quaternion pivot-locked rotation + oriented Move/Scale) ----
    fun onGizmoDragStart() {
        gizmoDragPushed = false
        gizmoSession = null
    }

    fun onGizmoHandleDragStart(handle: GizmoHandle, touchX: Float, touchY: Float, w: Int, h: Int) {
        gizmoDragPushed = false
        val state = _uiState.value
        val active = state.scene.activeObject ?: return
        if (active.locked || handle == GizmoHandle.NONE) return
        val pivotWorld = com.example.render.ViewportGLRenderer.computeGizmoCenter(
            active, active.transform, state.editMode, state.settings.transformPivot, state.cursor3D
        )
        val selNormal = active.mesh?.selectedFaces?.firstOrNull()?.let {
            active.mesh.faces.getOrNull(it)?.normal(active.mesh.vertices)
        }
        val (axX, axY, axZ) = GizmoMath.computeBasis(
            state.settings.transformOrientation, active.transform.toRotationMatrix(), selNormal
        )
        val axisDirWorld = when (handle.axis) {
            TransformAxis.X -> axX
            TransformAxis.Y -> axY
            TransformAxis.Z -> axZ
            else -> Vec3.UP
        }
        val editTargets = if (state.editMode != EditMode.OBJECT && active.mesh != null) {
            when (state.editMode) {
                EditMode.VERTEX -> active.mesh.selectedVertices
                EditMode.EDGE -> active.mesh.selectedEdges.flatMap { listOf(it.a, it.b) }.toSet()
                EditMode.FACE -> active.mesh.selectedFaces.flatMap { active.mesh.faces.getOrNull(it)?.vertexIndices.orEmpty() }.toSet()
                EditMode.OBJECT -> emptySet()
            }
        } else emptySet()

        gizmoSession = GizmoDragSession(
            objectId = active.id,
            handle = handle,
            startTransform = active.transform,
            startMesh = active.mesh,
            pivotWorld = pivotWorld,
            axisDirWorld = axisDirWorld,
            editTargetVerts = editTargets
        )
    }

    fun onGizmoHandleDrag(handle: GizmoHandle, touchX: Float, touchY: Float, dx: Float, dy: Float, w: Int, h: Int) {
        val state = _uiState.value
        val active = state.scene.activeObject ?: return
        if (active.locked) return
        val session = gizmoSession ?: run {
            onGizmoHandleDragStart(handle, touchX, touchY, w, h)
            gizmoSession ?: return
        }
        if (!gizmoDragPushed) {
            val label = when (handle.mode) {
                GizmoMode.MOVE -> "Mover"
                GizmoMode.ROTATE -> "Rotacionar"
                GizmoMode.SCALE -> "Escalar"
                GizmoMode.NONE -> state.activeTool.label
            }
            history.push("$label ${active.name}", state.scene)
            gizmoDragPushed = true
        }

        val snap = state.settings.snapEnabled
        val step = state.settings.snapStep.coerceAtLeast(0.05f)
        fun snapVal(v: Float, s: Float): Float = if (snap) round(v / s) * s else v

        val pivotScreen = state.camera.projectToScreen(session.pivotWorld, w, h)
        val p1 = state.camera.projectToScreen(session.pivotWorld + session.axisDirWorld, w, h)
        val moveScale = state.camera.distance * 0.0040f
        val deltaScalar = if (pivotScreen != null && p1 != null) {
            val ax = p1.x - pivotScreen.x
            val ay = p1.y - pivotScreen.y
            val len = kotlin.math.sqrt(ax * ax + ay * ay).coerceAtLeast(1f)
            ((dx * ax + dy * ay) / len) * moveScale
        } else {
            when (handle.axis) {
                TransformAxis.X -> dx * moveScale
                TransformAxis.Y -> -dy * moveScale
                TransformAxis.Z -> (dy - dx) * 0.5f * moveScale
                else -> 0f
            }
        }

        when (handle.mode) {
            GizmoMode.MOVE -> {
                session.cumulativeMove += deltaScalar
                val appliedMove = snapVal(session.cumulativeMove, step)
                val worldDelta = session.axisDirWorld * appliedMove

                if (state.editMode != EditMode.OBJECT && session.startMesh != null && session.editTargetVerts.isNotEmpty()) {
                    val invModel = session.startTransform.toMatrix().inverted() ?: return
                    val localDelta = invModel.transformVector(worldDelta)
                    val updated = ModelingOps.translateSelection(
                        session.startMesh, localDelta,
                        proportional = state.settings.proportionalEditing,
                        radius = state.settings.proportionalRadius,
                        targets = session.editTargetVerts
                    )
                    updateSceneSilently { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == session.objectId) it.copy(mesh = updated) else it })
                    }
                } else {
                    val nextT = session.startTransform.copy(position = session.startTransform.position + worldDelta)
                    updateSceneSilently { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == session.objectId) it.copy(transform = nextT) else it })
                    }
                }
            }
            GizmoMode.ROTATE -> {
                val angleDelta = if (pivotScreen != null) {
                    GizmoMath.computeScreenRotationDeg(
                        touchX = touchX,
                        touchY = touchY,
                        dx = dx,
                        dy = dy,
                        pivotScreen = pivotScreen,
                        axisWorld = session.axisDirWorld,
                        eyePos = state.camera.eyePosition,
                        pivotWorld = session.pivotWorld,
                        project = { pt -> state.camera.projectToScreen(pt, w, h) }
                    )
                } else (dx - dy) * 0.55f
                session.cumulativeAngleDeg += angleDelta
                val appliedAngle = if (snap) round(session.cumulativeAngleDeg / 15f) * 15f else session.cumulativeAngleDeg

                if (state.editMode != EditMode.OBJECT && session.startMesh != null && session.editTargetVerts.isNotEmpty()) {
                    val invModel = session.startTransform.toMatrix().inverted() ?: return
                    val localPivot = invModel.transformPoint(session.pivotWorld)
                    val localAxis = invModel.transformVector(session.axisDirWorld).normalized()
                    val q = Quat.fromAxisAngleDeg(localAxis, appliedAngle)
                    val verts = session.startMesh.vertices.mapIndexed { idx, v ->
                        if (idx in session.editTargetVerts) localPivot + q.transformVector(v - localPivot) else v
                    }
                    val updated = session.startMesh.withVersionBump(vertices = verts)
                    updateSceneSilently { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == session.objectId) it.copy(mesh = updated) else it })
                    }
                } else {
                    val nextT = session.startTransform.rotatedAroundWorldPoint(
                        worldPivot = session.pivotWorld,
                        worldAxis = session.axisDirWorld,
                        angleDeg = appliedAngle
                    )
                    updateSceneSilently { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == session.objectId) it.copy(transform = nextT) else it })
                    }
                }
            }
            GizmoMode.SCALE -> {
                session.cumulativeScale += deltaScalar * 0.85f
                val appliedDelta = snapVal(session.cumulativeScale, 0.1f)
                if (state.editMode != EditMode.OBJECT && session.startMesh != null && session.editTargetVerts.isNotEmpty()) {
                    val invModel = session.startTransform.toMatrix().inverted() ?: return
                    val localPivot = invModel.transformPoint(session.pivotWorld)
                    val factor = (1f + appliedDelta).coerceIn(0.1f, 10f)
                    val sv = when (handle.axis) {
                        TransformAxis.X -> Vec3(factor, 1f, 1f)
                        TransformAxis.Y -> Vec3(1f, factor, 1f)
                        TransformAxis.Z -> Vec3(1f, 1f, factor)
                        else -> Vec3(factor, factor, factor)
                    }
                    val verts = session.startMesh.vertices.mapIndexed { idx, v ->
                        if (idx in session.editTargetVerts) localPivot + (v - localPivot) * sv else v
                    }
                    val updated = session.startMesh.withVersionBump(vertices = verts)
                    updateSceneSilently { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == session.objectId) it.copy(mesh = updated) else it })
                    }
                } else {
                    val s = session.startTransform.scale
                    val nextScale = when (handle.axis) {
                        TransformAxis.X -> s.copy(x = (s.x + appliedDelta).coerceIn(0.05f, 20f))
                        TransformAxis.Y -> s.copy(y = (s.y + appliedDelta).coerceIn(0.05f, 20f))
                        TransformAxis.Z -> s.copy(z = (s.z + appliedDelta).coerceIn(0.05f, 20f))
                        else -> s
                    }
                    val nextT = if (state.settings.transformPivot == TransformPivot.CURSOR_3D) {
                        session.startTransform.scaledAroundWorldPoint(session.pivotWorld, nextScale)
                    } else {
                        session.startTransform.copy(scale = nextScale)
                    }
                    updateSceneSilently { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == session.objectId) it.copy(transform = nextT) else it })
                    }
                }
            }
            GizmoMode.NONE -> {}
        }
    }

    fun onGizmoDrag(axis: TransformAxis, dx: Float, dy: Float, w: Int, h: Int) {
        val tool = _uiState.value.activeTool
        val handle = when (tool) {
            TransformTool.ROTATE -> when (axis) {
                TransformAxis.X -> GizmoHandle.ROTATE_X
                TransformAxis.Y -> GizmoHandle.ROTATE_Y
                TransformAxis.Z -> GizmoHandle.ROTATE_Z
                else -> GizmoHandle.NONE
            }
            TransformTool.SCALE -> when (axis) {
                TransformAxis.X -> GizmoHandle.SCALE_X
                TransformAxis.Y -> GizmoHandle.SCALE_Y
                TransformAxis.Z -> GizmoHandle.SCALE_Z
                else -> GizmoHandle.NONE
            }
            else -> when (axis) {
                TransformAxis.X -> GizmoHandle.MOVE_X
                TransformAxis.Y -> GizmoHandle.MOVE_Y
                TransformAxis.Z -> GizmoHandle.MOVE_Z
                else -> GizmoHandle.NONE
            }
        }
        if (handle != GizmoHandle.NONE) {
            onGizmoHandleDrag(handle, w * 0.5f, h * 0.5f, dx, dy, w, h)
        }
    }

    fun onGizmoDragEnd() {
        gizmoDragPushed = false
        gizmoSession = null
        _uiState.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo, undoHistory = history.undoEntries) }
    }

    // ---- Digital Sculpting ----
    fun updateSculptSettings(transform: (SculptSettings) -> SculptSettings) {
        _uiState.update { it.copy(sculptSettings = transform(it.sculptSettings)) }
    }

    fun onSculptStroke(sx: Float, sy: Float, dx: Float, dy: Float, w: Int, h: Int, isFirst: Boolean, pressure: Float = 1f) {
        val state = _uiState.value
        if (state.sculptSettings.activeBrush == SculptBrush.TRIM) {
            val current = cut
            when {
                sx.isNaN() -> cut = null // cancelled by a second finger
                isFirst || current == null -> cut = CutStroke(sx, sy, sx, sy, w, h)
                else -> { current.x1 = sx; current.y1 = sy }
            }
            return
        }
        if (state.sculptSettings.activeBrush == SculptBrush.GRAB) {
            grabStroke(sx, sy, w, h, isFirst, pressure)
            return
        }
        val active = state.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val ray = state.camera.screenPointToRay(sx, sy, w, h)
        val model = active.transform.toMatrix()
        val hit = mesh.raycast(ray, model) ?: return
        val inv = model.inverted() ?: return
        val hitLocal = inv.transformPoint(hit.third)
        val faceNormal = mesh.faces.getOrNull(hit.second)?.normal(mesh.vertices) ?: Vec3.UP

        if (!sculptStrokePushed || isFirst) {
            history.push("Esculpir (${state.sculptSettings.activeBrush.label})", state.scene)
            sculptStrokePushed = true
            lastSculptHitLocal = hitLocal
        }
        val from = lastSculptHitLocal ?: hitLocal

        // Arrasto rápido: preenche o caminho com pinceladas intermediárias
        val spacing = state.sculptSettings.radius.coerceAtLeast(0.08f) * 0.15f
        // Pinceladas por distância percorrida, não por evento de toque: sem calombos com o dedo lento
        val travelled = (from.distanceTo(hitLocal) / spacing).toInt()
        if (!isFirst && travelled == 0) return
        lastSculptHitLocal = hitLocal
        val steps = travelled.coerceIn(1, 6)
        val segment = (hitLocal - from) / steps.toFloat()

        var nextMesh = mesh
        for (step in 1..steps) {
            nextMesh = SculptEngine.applyStroke(
                mesh = nextMesh,
                hitPointLocal = from.lerp(hitLocal, step / steps.toFloat()),
                brushNormalLocal = faceNormal,
                dragDeltaLocal = segment,
                pressure = pressure,
                settings = state.sculptSettings.copy(strength = state.sculptSettings.strength * 0.5f)
            )
        }
        val shaded = if (state.sculptSettings.activeBrush == SculptBrush.MASK) nextMesh else nextMesh.copy(smoothShading = true)
        updateSceneSilently { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = shaded) else it })
        }
    }

    fun onSculptStrokeEnd() {
        cut?.let { applyCut(it) }
        cut = null
        grab = null
        sculptStrokePushed = false
        lastSculptHitLocal = null
        _uiState.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo, undoHistory = history.undoEntries) }
    }

    fun clearSculptMask() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        commitScene("Limpar Máscara") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = SculptEngine.clearMask(mesh)) else it })
        }
    }

    fun subdivideForSculpt() {
        subdivideSurfaceForSculpt()
    }

    fun subdivideSurfaceForSculpt() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val maxTris = _uiState.value.sculptSettings.maxTriangleBudget
        if (mesh.triangleCount >= maxTris) {
            showStatus("Limite de densidade atingido ($maxTris tris)")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.Default) {
                SculptEngine.subdivisionSurface(mesh, levels = 1, maxTriangles = maxTris)
            }
            commitScene("Subdivision Surface") { sc ->
                sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = result) else it })
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Subdivision Surface: ${result.vertexCount} verts • ${result.triangleCount} tris"
                )
            }
        }
    }

    fun voxelRemeshActive() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val voxelSize = _uiState.value.sculptSettings.voxelSize
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.Default) {
                SculptEngine.voxelRemesh(mesh, voxelSize = voxelSize, maxCellsPerAxis = 26)
            }
            commitScene("Voxel Remesh") { sc ->
                sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = result) else it })
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Voxel Remesh: ${result.vertexCount} verts • ${result.triangleCount} tris"
                )
            }
        }
    }

    fun smoothActiveMesh() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.Default) {
                ModelingOps.laplacianSmooth(mesh, factor = 0.40f, iterations = 2)
            }
            commitScene("Suavizar Malha") { sc ->
                sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = result) else it })
            }
            _uiState.update { it.copy(isBusy = false, statusMessage = "Malha suavizada") }
        }
    }

    fun recalculateNormalsActive() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.Default) {
                ModelingOps.recalculateNormalsOutward(mesh).withVersionBump(smoothShading = true)
            }
            commitScene("Recalcular Normais") { sc ->
                sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = result) else it })
            }
            _uiState.update { it.copy(isBusy = false, statusMessage = "Normais recalculadas") }
        }
    }

    // ---- Object & Hierarchy Operations ----
    fun selectObject(id: String, multi: Boolean = false) {
        _uiState.update { s ->
            val nextSet = if (multi) {
                if (id in s.scene.selectedObjectIds) s.scene.selectedObjectIds - id else s.scene.selectedObjectIds + id
            } else setOf(id)
            s.copy(
                scene = s.scene.copy(selectedObjectIds = nextSet, activeObjectId = id),
                selectedMaterialId = s.scene.objects.firstOrNull { it.id == id }?.materialId ?: s.selectedMaterialId
            )
        }
    }

    fun selectAllObjects() {
        _uiState.update { s ->
            val visibleIds = s.scene.objects.filter { it.visible && !it.locked }.map { it.id }.toSet()
            s.copy(scene = s.scene.copy(selectedObjectIds = visibleIds, activeObjectId = s.scene.activeObjectId ?: visibleIds.firstOrNull()))
        }
        showStatus("Todos os objetos selecionados")
    }

    fun clearSelection() {
        _uiState.update { s ->
            val active = s.scene.activeObject
            if (s.editMode != EditMode.OBJECT && active?.mesh != null) {
                val cleared = active.mesh.withVersionBump(
                    selectedVertices = emptySet(),
                    selectedEdges = emptySet(),
                    selectedFaces = emptySet()
                )
                s.copy(scene = s.scene.copy(objects = s.scene.objects.map { if (it.id == active.id) it.copy(mesh = cleared) else it }))
            } else {
                s.copy(scene = s.scene.copy(selectedObjectIds = emptySet(), activeObjectId = null))
            }
        }
        showStatus("Seleção limpa")
    }

    fun invertSelection() {
        _uiState.update { s ->
            val allIds = s.scene.objects.filter { it.visible && !it.locked }.map { it.id }.toSet()
            val inverted = allIds - s.scene.selectedObjectIds
            s.copy(scene = s.scene.copy(selectedObjectIds = inverted, activeObjectId = inverted.firstOrNull()))
        }
        showStatus("Seleção invertida")
    }

    fun selectObjectsByType(type: SceneObjectType) {
        _uiState.update { s ->
            val ids = s.scene.objects.filter { it.type == type && it.visible }.map { it.id }.toSet()
            s.copy(scene = s.scene.copy(selectedObjectIds = ids, activeObjectId = ids.firstOrNull()))
        }
    }

    fun applyModifier(label: String, change: (com.example.geometry.EditableMesh) -> com.example.geometry.EditableMesh) {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        if (mesh.triangleCount > 20000) {
            showStatus("Malha grande demais para $label")
            return
        }
        val next = change(mesh)
        commitScene(label) { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = next) else it })
        }
        showStatus("$label aplicado")
    }

    // ---- Non-destructive modifier stack ----
    fun addModifier(type: ModifierType) {
        val active = _uiState.value.scene.activeObject ?: return
        if (active.type != SceneObjectType.MESH || active.mesh == null) return
        val modifier = MeshModifier(type = type)
        commitScene("Adicionar ${type.label}") { sc ->
            sc.copy(objects = sc.objects.map {
                if (it.id == active.id) it.copy(modifiers = it.modifiers + modifier) else it
            })
        }
        showStatus("${type.label} adicionado à pilha")
    }

    fun updateModifier(modifierId: String, transform: (MeshModifier) -> MeshModifier) {
        val active = _uiState.value.scene.activeObject ?: return
        commitScene("Ajustar modificador") { sc ->
            sc.copy(objects = sc.objects.map { obj ->
                if (obj.id == active.id) obj.copy(
                    modifiers = obj.modifiers.map { modifier ->
                        if (modifier.id == modifierId) transform(modifier) else modifier
                    }
                ) else obj
            })
        }
    }

    fun removeModifier(modifierId: String) {
        val active = _uiState.value.scene.activeObject ?: return
        commitScene("Remover modificador") { sc ->
            sc.copy(objects = sc.objects.map { obj ->
                if (obj.id == active.id) obj.copy(modifiers = obj.modifiers.filterNot { it.id == modifierId }) else obj
            })
        }
        showStatus("Modificador removido; malha original preservada")
    }

    fun moveModifier(modifierId: String, direction: Int) {
        val active = _uiState.value.scene.activeObject ?: return
        commitScene("Reordenar modificadores") { sc ->
            sc.copy(objects = sc.objects.map { obj ->
                if (obj.id != active.id) obj else {
                    val items = obj.modifiers.toMutableList()
                    val from = items.indexOfFirst { it.id == modifierId }
                    val to = (from + direction).coerceIn(0, items.lastIndex)
                    if (from >= 0 && from != to) {
                        val item = items.removeAt(from)
                        items.add(to, item)
                    }
                    obj.copy(modifiers = items)
                }
            })
        }
    }

    fun applyModifiers() {
        val active = _uiState.value.scene.activeObject ?: return
        val evaluated = active.evaluatedMesh ?: return
        if (evaluated.triangleCount > 24000) {
            showStatus("Resultado muito pesado para aplicar neste dispositivo")
            return
        }
        commitScene("Aplicar modificadores") { sc ->
            sc.copy(objects = sc.objects.map { obj ->
                if (obj.id == active.id) obj.copy(mesh = evaluated, modifiers = emptyList()) else obj
            })
        }
        showStatus("Modificadores aplicados à malha")
    }

    fun addPrimitive(type: PrimitiveType, params: PrimitiveParams = PrimitiveParams()) {
        val mesh = Primitives.create(type, params)
        val count = _uiState.value.scene.objects.count { it.name.startsWith(type.label) }
        val offset = if (count == 0) Vec3.ZERO else Vec3((count % 3) * 1.4f - 1.0f, 0f, (count / 3) * 1.4f)
        val obj = SceneObject(
            name = if (count == 0) type.label else "${type.label} ${count + 1}",
            type = SceneObjectType.MESH,
            collectionId = _uiState.value.scene.collections.firstOrNull()?.id ?: "col_default",
            transform = Transform(position = offset),
            mesh = mesh,
            materialId = _uiState.value.scene.materials.firstOrNull()?.id ?: "mat_default"
        )
        commitScene("Adicionar ${type.label}") { sc ->
            sc.copy(objects = sc.objects + obj, selectedObjectIds = setOf(obj.id), activeObjectId = obj.id)
        }
        showStatus("Adicionado: ${obj.name}")
    }

    fun addLight(type: LightType = LightType.POINT) {
        val count = _uiState.value.scene.objects.count { it.type == SceneObjectType.LIGHT }
        val obj = SceneObject(
            name = "Luz ${type.label} ${count + 1}",
            type = SceneObjectType.LIGHT,
            collectionId = _uiState.value.scene.collections.firstOrNull()?.id ?: "col_default",
            transform = Transform(position = Vec3(-3.0f + count * 1.6f, 4.2f, 2.5f)),
            lightData = LightData(type = type, colorArgb = 0xFFFFF4E0L, intensity = 1.2f)
        )
        commitScene("Adicionar ${obj.name}") { sc ->
            sc.copy(objects = sc.objects + obj, selectedObjectIds = setOf(obj.id), activeObjectId = obj.id)
        }
    }

    fun addCamera() {
        val count = _uiState.value.scene.objects.count { it.type == SceneObjectType.CAMERA }
        val obj = SceneObject(
            name = "Camera ${count + 1}",
            type = SceneObjectType.CAMERA,
            collectionId = _uiState.value.scene.collections.firstOrNull()?.id ?: "col_default",
            transform = Transform(position = Vec3(-4.0f, 3.0f, 5.2f), rotationDeg = Vec3(-20f, -35f, 0f)),
            cameraData = CameraData()
        )
        commitScene("Adicionar ${obj.name}") { sc ->
            sc.copy(objects = sc.objects + obj, selectedObjectIds = setOf(obj.id), activeObjectId = obj.id, activeCameraObjectId = obj.id)
        }
    }

    fun toggleVisibility(id: String) {
        commitScene("Alternar visibilidade") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == id) it.copy(visible = !it.visible) else it })
        }
    }

    fun toggleLock(id: String) {
        commitScene("Alternar bloqueio") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == id) it.copy(locked = !it.locked) else it })
        }
    }

    fun renameObject(id: String, newName: String) {
        if (newName.isBlank()) return
        commitScene("Renomear") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == id) it.copy(name = newName.trim()) else it })
        }
    }

    fun duplicateObject(id: String) {
        val src = _uiState.value.scene.objects.firstOrNull { it.id == id } ?: return
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} Cópia",
            transform = src.transform.copy(position = src.transform.position + Vec3(0.9f, 0f, 0.4f))
        )
        commitScene("Duplicar ${src.name}") { sc ->
            sc.copy(objects = sc.objects + copy, selectedObjectIds = setOf(copy.id), activeObjectId = copy.id)
        }
    }

    fun deleteObject(id: String) {
        commitScene("Excluir objeto") { sc ->
            val rem = sc.objects.filterNot { it.id == id }
            sc.copy(
                objects = rem,
                selectedObjectIds = sc.selectedObjectIds - id,
                activeObjectId = if (sc.activeObjectId == id) rem.firstOrNull()?.id else sc.activeObjectId
            )
        }
    }

    fun addCollection(name: String) {
        val col = SceneCollection(name = name.ifBlank { "Coleção ${_uiState.value.scene.collections.size + 1}" })
        commitScene("Criar coleção") { sc -> sc.copy(collections = sc.collections + col) }
    }

    fun toggleCollectionVisibility(id: String) {
        commitScene("Visibilidade da coleção") { sc ->
            sc.copy(collections = sc.collections.map { if (it.id == id) it.copy(visible = !it.visible) else it })
        }
    }

    fun toggleCollectionExpanded(id: String) {
        updateSceneSilently { sc ->
            sc.copy(collections = sc.collections.map { if (it.id == id) it.copy(expanded = !it.expanded) else it })
        }
    }

    fun moveObjectToCollection(objectId: String, collectionId: String) {
        commitScene("Mover para coleção") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == objectId) it.copy(collectionId = collectionId) else it })
        }
    }

    // ---- Transform Editing ----
    fun updateActiveTransform(transform: (Transform) -> Transform) {
        val active = _uiState.value.scene.activeObject ?: return
        commitScene("Transformar ${active.name}") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(transform = transform(it.transform)) else it })
        }
    }

    fun applyTransformToMesh() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val baked = ModelingOps.bakeVertices(mesh, active.transform.toMatrix())
        commitScene("Aplicar Transformação") { sc ->
            sc.copy(objects = sc.objects.map {
                if (it.id == active.id) it.copy(mesh = baked, transform = Transform()) else it
            })
        }
        showStatus("Transformação aplicada à malha")
    }

    fun centerPivot() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val center = mesh.computeCenter()
        updateActiveTransform { it.copy(pivot = center) }
        showStatus("Pivô centralizado")
    }

    fun alignToGround() {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val minY = mesh.computeBoundingBox().first.y * active.transform.scale.y
        updateActiveTransform { it.copy(position = it.position.copy(y = -minY)) }
        showStatus("Alinhado ao chão (Y=0)")
    }

    // ---- Light & Camera Editing ----
    fun updateActiveLight(transform: (LightData) -> LightData) {
        val active = _uiState.value.scene.activeObject ?: return
        val ld = active.lightData ?: return
        commitScene("Editar luz") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(lightData = transform(ld)) else it })
        }
    }

    fun updateActiveCamera(transform: (CameraData) -> CameraData) {
        val active = _uiState.value.scene.activeObject ?: return
        val cd = active.cameraData ?: return
        commitScene("Editar câmera") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(cameraData = transform(cd)) else it })
        }
    }

    // ---- Polygonal Modeling Tools ----
    fun applyModelingTool(tool: ModelingTool) {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.Default) {
                when (tool) {
                    ModelingTool.EXTRUDE -> ModelingOps.extrudeSelectedFaces(mesh, 0.45f) to null
                    ModelingTool.INSET -> ModelingOps.insetSelectedFaces(mesh, 0.28f) to null
                    ModelingTool.BEVEL -> ModelingOps.bevelMesh(mesh, 0.16f) to null
                    ModelingTool.LOOP_CUT -> ModelingOps.loopCut(mesh, 1) to null
                    ModelingTool.SUBDIVIDE -> ModelingOps.subdivideAll(mesh) to null
                    ModelingTool.MERGE -> ModelingOps.mergeSelectedVertices(mesh) to null
                    ModelingTool.DISSOLVE -> ModelingOps.dissolveSelected(mesh) to null
                    ModelingTool.DELETE -> ModelingOps.deleteSelected(mesh) to null
                    ModelingTool.DUPLICATE -> ModelingOps.duplicateSelectedFaces(mesh) to null
                    ModelingTool.SEPARATE -> {
                        val pair = ModelingOps.separateSelectedFaces(mesh)
                        if (pair != null) pair.first to pair.second else mesh to null
                    }
                    ModelingTool.BRIDGE -> ModelingOps.bridgeSelectedEdges(mesh) to null
                    ModelingTool.FILL -> ModelingOps.fillSelectedVertices(mesh) to null
                    ModelingTool.RECALC_NORMALS -> ModelingOps.recalculateNormalsOutward(mesh) to null
                    ModelingTool.MIRROR -> ModelingOps.mirrorX(mesh) to null
                    ModelingTool.SMOOTH -> ModelingOps.laplacianSmooth(mesh, 0.35f, 1) to null
                }
            }
            commitScene(tool.label) { sc ->
                val updatedObjs = sc.objects.map { if (it.id == active.id) it.copy(mesh = result.first) else it }
                val sepMesh = result.second
                if (sepMesh != null) {
                    val sepObj = active.copy(id = UUID.randomUUID().toString(), name = "${active.name}_Separado", mesh = sepMesh)
                    sc.copy(objects = updatedObjs + sepObj)
                } else {
                    sc.copy(objects = updatedObjs)
                }
            }
            val redoOp = when (tool) {
                ModelingTool.EXTRUDE, ModelingTool.INSET, ModelingTool.BEVEL, ModelingTool.LOOP_CUT ->
                    LastModelingOp(objectId = active.id, tool = tool, baseMesh = mesh)
                else -> null
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastModelingOp = redoOp,
                    statusMessage = "${tool.label} aplicado"
                )
            }
        }
    }

    fun adjustLastModelingOp(transform: (LastModelingOp) -> LastModelingOp) {
        val current = _uiState.value.lastModelingOp ?: return
        val next = transform(current)
        val recomputed = when (next.tool) {
            ModelingTool.EXTRUDE -> ModelingOps.extrudeSelectedFaces(next.baseMesh, next.extrudeAmount)
            ModelingTool.INSET -> ModelingOps.insetSelectedFaces(next.baseMesh, next.insetFactor, next.insetDepth)
            ModelingTool.BEVEL -> ModelingOps.bevelMesh(next.baseMesh, next.bevelAmount, next.bevelSegments)
            ModelingTool.LOOP_CUT -> ModelingOps.loopCut(next.baseMesh, next.loopCutAxis, next.loopCutCount)
            else -> return
        }
        updateSceneSilently { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == next.objectId) it.copy(mesh = recomputed) else it })
        }
        _uiState.update { it.copy(lastModelingOp = next) }
    }

    fun dismissLastModelingOp() {
        _uiState.update { it.copy(lastModelingOp = null) }
    }

    // ---- Materials & Textures ----
    fun assignMaterialToActive(materialId: String) {
        val active = _uiState.value.scene.activeObject ?: return
        commitScene("Aplicar material") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(materialId = materialId) else it })
        }
        _uiState.update { it.copy(selectedMaterialId = materialId) }
    }

    fun createNewMaterial(name: String) {
        val mat = MaterialData(
            id = "mat_${UUID.randomUUID().toString().take(8)}",
            name = name.ifBlank { "Material ${_uiState.value.scene.materials.size + 1}" },
            colorArgb = 0xFF4F8FFFL
        )
        commitScene("Criar material") { sc -> sc.copy(materials = sc.materials + mat) }
        assignMaterialToActive(mat.id)
    }

    fun updateMaterial(materialId: String, transform: (MaterialData) -> MaterialData) {
        commitScene("Editar material") { sc ->
            sc.copy(materials = sc.materials.map { if (it.id == materialId) transform(it) else it })
        }
    }

    fun setMaterialCustomTexture(materialId: String, uri: Uri) {
        updateMaterial(materialId) {
            it.copy(textureType = ProceduralTextureType.CUSTOM, customTextureUri = uri.toString())
        }
        showStatus("Textura aplicada")
    }

    // ---- Animation ----
    fun togglePlayback() {
        val playing = !_uiState.value.scene.animation.isPlaying
        updateSceneSilently { sc -> sc.copy(animation = sc.animation.copy(isPlaying = playing)) }
        if (playing) {
            playbackJob?.cancel()
            playbackJob = viewModelScope.launch {
                while (_uiState.value.scene.animation.isPlaying) {
                    val anim = _uiState.value.scene.animation
                    val delayMs = (1000L / anim.fps.coerceIn(1, 120))
                    delay(delayMs)
                    val next = if (anim.currentFrame >= anim.endFrame) {
                        if (anim.loop) anim.startFrame else {
                            updateSceneSilently { it.copy(animation = it.animation.copy(isPlaying = false)) }
                            anim.endFrame
                        }
                    } else anim.currentFrame + 1
                    updateSceneSilently { it.copy(animation = it.animation.copy(currentFrame = next)) }
                }
            }
        } else {
            playbackJob?.cancel()
        }
    }

    fun setAnimationFrame(frame: Int) {
        updateSceneSilently { sc ->
            sc.copy(animation = sc.animation.copy(currentFrame = frame.coerceIn(sc.animation.startFrame, sc.animation.endFrame)))
        }
    }

    fun stepAnimationFrame(delta: Int) {
        val anim = _uiState.value.scene.animation
        setAnimationFrame(anim.currentFrame + delta)
    }

    fun setAnimationStartFrame(startFrame: Int) {
        updateSceneSilently { sc ->
            val safe = startFrame.coerceIn(0, (sc.animation.endFrame - 1).coerceAtLeast(0))
            sc.copy(animation = sc.animation.copy(startFrame = safe, currentFrame = sc.animation.currentFrame.coerceAtLeast(safe)))
        }
    }

    fun setAnimationFps(fps: Int) {
        updateSceneSilently { sc -> sc.copy(animation = sc.animation.copy(fps = fps)) }
    }

    fun setAnimationLoop(loop: Boolean) {
        updateSceneSilently { sc -> sc.copy(animation = sc.animation.copy(loop = loop)) }
    }

    fun setAnimationEndFrame(endFrame: Int) {
        updateSceneSilently { sc ->
            val safe = endFrame.coerceIn((sc.animation.startFrame + 1).coerceAtLeast(10), 600)
            sc.copy(animation = sc.animation.copy(endFrame = safe, currentFrame = sc.animation.currentFrame.coerceAtMost(safe)))
        }
    }

    fun deleteKeyframesAtCurrentFrame(property: KeyframeProperty? = null) {
        val active = _uiState.value.scene.activeObject ?: return
        val frame = _uiState.value.scene.animation.currentFrame
        commitScene("Remover keyframe (Q$frame)") { sc ->
            val track = sc.animation.tracks[active.id] ?: return@commitScene sc
            val nextKfs = track.keyframes.filterNot { kf ->
                kf.frame == frame && (property == null || kf.property == property)
            }
            val next = sc.animation.tracks.toMutableMap().apply {
                put(active.id, track.copy(keyframes = nextKfs))
            }
            sc.copy(animation = sc.animation.copy(tracks = next))
        }
        showStatus("Keyframe removido no quadro $frame")
    }

    // ---- UV Unwrap & Transform ----
    fun unwrapActiveMesh(mode: UvUnwrapMode) {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val rawFaces = mesh.faces.map { face ->
            val n = face.normal(mesh.vertices)
            val ax = kotlin.math.abs(n.x); val ay = kotlin.math.abs(n.y); val az = kotlin.math.abs(n.z)
            val uvs = face.vertexIndices.map { vi ->
                val v = mesh.vertices.getOrElse(vi) { Vec3.ZERO }
                when (mode) {
                    UvUnwrapMode.PLANAR_Y -> Vec2(v.x * 0.5f + 0.5f, v.z * 0.5f + 0.5f)
                    UvUnwrapMode.PLANAR_Z -> Vec2(v.x * 0.5f + 0.5f, v.y * 0.5f + 0.5f)
                    UvUnwrapMode.CYLINDRICAL -> {
                        val angle = kotlin.math.atan2(v.z.toDouble(), v.x.toDouble()).toFloat()
                        Vec2((angle / (2f * Math.PI.toFloat())) + 0.5f, v.y * 0.5f + 0.5f)
                    }
                    UvUnwrapMode.BOX -> when {
                        ay >= ax && ay >= az -> Vec2(v.x * 0.5f + 0.5f, v.z * 0.5f + 0.5f)
                        ax >= az -> Vec2(v.z * 0.5f + 0.5f, v.y * 0.5f + 0.5f)
                        else -> Vec2(v.x * 0.5f + 0.5f, v.y * 0.5f + 0.5f)
                    }
                    UvUnwrapMode.RESET -> Vec2(0.5f, 0.5f)
                }
            }
            face.copy(uvs = uvs)
        }
        val allUvs = rawFaces.flatMap { it.uvs }
        val minU = allUvs.minOfOrNull { it.x } ?: 0f
        val maxU = allUvs.maxOfOrNull { it.x } ?: 1f
        val minV = allUvs.minOfOrNull { it.y } ?: 0f
        val maxV = allUvs.maxOfOrNull { it.y } ?: 1f
        val spanU = (maxU - minU).coerceAtLeast(0.001f)
        val spanV = (maxV - minV).coerceAtLeast(0.001f)
        val normalizedFaces = if (mode == UvUnwrapMode.RESET) rawFaces else rawFaces.map { face ->
            face.copy(uvs = face.uvs.map { uv ->
                Vec2(
                    0.06f + ((uv.x - minU) / spanU) * 0.88f,
                    0.06f + ((uv.y - minV) / spanV) * 0.88f
                )
            })
        }
        val nextMesh = mesh.withVersionBump(faces = normalizedFaces)
        commitScene("Desembrulhar UV (${mode.label})") { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = nextMesh) else it })
        }
        showStatus("UV: ${mode.label}")
    }

    fun transformActiveUvs(dx: Float, dy: Float, scale: Float = 1f, rotateDeg: Float = 0f) {
        val active = _uiState.value.scene.activeObject ?: return
        val mesh = active.mesh ?: return
        val rad = Math.toRadians(rotateDeg.toDouble())
        val cosR = kotlin.math.cos(rad).toFloat()
        val sinR = kotlin.math.sin(rad).toFloat()
        val nextFaces = mesh.faces.map { face ->
            val srcUvs = if (face.uvs.size == face.vertexIndices.size) face.uvs else face.vertexIndices.map { vi ->
                val v = mesh.vertices.getOrElse(vi) { Vec3.ZERO }
                Vec2(v.x * 0.5f + 0.5f, v.y * 0.5f + 0.5f)
            }
            val updated = srcUvs.map { uv ->
                val rx = (uv.x - 0.5f) * scale
                val ry = (uv.y - 0.5f) * scale
                val nx = rx * cosR - ry * sinR + 0.5f + dx
                val ny = rx * sinR + ry * cosR + 0.5f + dy
                Vec2(nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
            }
            face.copy(uvs = updated)
        }
        updateSceneSilently { sc ->
            sc.copy(objects = sc.objects.map { if (it.id == active.id) it.copy(mesh = mesh.withVersionBump(faces = nextFaces)) else it })
        }
    }

    fun updateCompositingConfig(transform: (CompositingConfig) -> CompositingConfig) {
        _uiState.update { it.copy(compositingConfig = transform(it.compositingConfig)) }
    }

    fun addRobloxRig() {
        val scene = _uiState.value.scene
        if (scene.objects.any { it.name.startsWith("R6 ") }) return
        val rig = com.example.animation.RobloxRig.createObjects(scene.materials.firstOrNull()?.id ?: "mat_default")
        commitScene("Adicionar boneco R6") { sc ->
            // The untouched starting cube would sit inside the dummy, so hide it.
            val others = sc.objects.map { if (it.id == "obj_cube_default") it.copy(visible = false) else it }
            sc.copy(objects = others + rig, activeObjectId = rig.first().id, selectedObjectIds = setOf(rig.first().id))
        }
    }

    fun setActiveRotation(rotationDeg: Vec3) {
        val id = _uiState.value.scene.activeObjectId ?: return
        updateSceneSilently { sc ->
            sc.copy(objects = sc.objects.map {
                if (it.id == id) it.copy(transform = it.transform.copy(rotationDeg = rotationDeg)) else it
            })
        }
    }

    /** Stores position and rotation of every dummy part at the current frame. */
    fun recordRigPose(interpolation: InterpolationType) {
        val scene = _uiState.value.scene
        val frame = scene.animation.currentFrame
        val rig = scene.objects.filter { it.name.startsWith("R6 ") }
        if (rig.isEmpty()) return
        commitScene("Gravar pose (Q$frame)") { sc ->
            val tracks = sc.animation.tracks.toMutableMap()
            for (obj in rig) {
                val kept = tracks[obj.id]?.keyframes.orEmpty().filterNot {
                    it.frame == frame && it.property != KeyframeProperty.SCALE
                }
                val added = listOf(
                    KeyframeProperty.POSITION to obj.transform.position,
                    KeyframeProperty.ROTATION to obj.transform.rotationDeg
                ).map { (property, value) ->
                    Keyframe(java.util.UUID.randomUUID().toString(), frame, property, value, interpolation)
                }
                tracks[obj.id] = com.example.animation.ObjectAnimationTrack(obj.id, kept + added)
            }
            sc.copy(animation = sc.animation.copy(tracks = tracks))
        }
    }

    fun addKeyframe(property: KeyframeProperty, interpolation: InterpolationType) {
        val active = _uiState.value.scene.activeObject ?: return
        val anim = _uiState.value.scene.animation
        val value = when (property) {
            KeyframeProperty.POSITION -> active.transform.position
            KeyframeProperty.ROTATION -> active.transform.rotationDeg
            KeyframeProperty.SCALE -> active.transform.scale
        }
        val kf = Keyframe(
            id = UUID.randomUUID().toString(),
            frame = anim.currentFrame,
            property = property,
            value = value,
            interpolation = interpolation
        )
        commitScene("Keyframe ${property.label} (Q${anim.currentFrame})") { sc ->
            val oldTrack = sc.animation.tracks[active.id] ?: ObjectAnimationTrack(active.id)
            val filtered = oldTrack.keyframes.filterNot { it.frame == anim.currentFrame && it.property == property }
            val nextTracks = sc.animation.tracks.toMutableMap().apply {
                put(active.id, oldTrack.copy(keyframes = (filtered + kf).sortedBy { it.frame }))
            }
            sc.copy(animation = sc.animation.copy(tracks = nextTracks))
        }
        showStatus("Keyframe adicionado no quadro ${anim.currentFrame}")
    }

    fun duplicateKeyframe(objectId: String, keyframeId: String) {
        commitScene("Duplicar Keyframe") { sc ->
            val track = sc.animation.tracks[objectId] ?: return@commitScene sc
            val src = track.keyframes.firstOrNull { it.id == keyframeId } ?: return@commitScene sc
            val copy = src.copy(id = UUID.randomUUID().toString(), frame = (src.frame + 10).coerceAtMost(sc.animation.endFrame))
            val next = sc.animation.tracks.toMutableMap().apply {
                put(objectId, track.copy(keyframes = (track.keyframes + copy).sortedBy { it.frame }))
            }
            sc.copy(animation = sc.animation.copy(tracks = next))
        }
    }

    fun deleteKeyframe(objectId: String, keyframeId: String) {
        commitScene("Excluir Keyframe") { sc ->
            val track = sc.animation.tracks[objectId] ?: return@commitScene sc
            val next = sc.animation.tracks.toMutableMap().apply {
                put(objectId, track.copy(keyframes = track.keyframes.filterNot { it.id == keyframeId }))
            }
            sc.copy(animation = sc.animation.copy(tracks = next))
        }
    }

    // ---- Rendering ----
    fun updateRenderConfig(transform: (RenderConfig) -> RenderConfig) {
        _uiState.update { it.copy(renderConfig = transform(it.renderConfig)) }
    }

    fun setRenderPreviewBitmap(bitmap: Bitmap?) {
        _uiState.update { it.copy(lastRenderBitmap = bitmap, isRendering = false, statusMessage = if (bitmap != null) "Renderização concluída" else "Falha ao renderizar") }
    }

    // ---- Projects & Persistence ----
    fun newProject(name: String) {
        history.clear()
        val fresh = SceneState.defaultScene().copy(projectId = UUID.randomUUID().toString(), projectName = name.ifBlank { "Novo Projeto" })
        _uiState.update { it.copy(scene = fresh, canUndo = false, canRedo = false, undoHistory = emptyList(), recoveryAvailable = false) }
        showStatus("Projeto criado: ${fresh.projectName}")
    }

    fun createProjectFromTemplate(template: ProjectTemplate, customName: String = "") {
        history.clear()
        val name = customName.ifBlank { template.title }
        val defaultMats = com.example.materials.MaterialLibrary.presets
        val defaultMatId = com.example.materials.MaterialLibrary.DEFAULT_ID
        val lightId = "obj_light_key"
        val camId = "obj_camera_main"

        val baseLight = SceneObject(
            id = lightId,
            name = "Luz Principal",
            type = SceneObjectType.LIGHT,
            collectionId = "col_default",
            transform = Transform(position = Vec3(4.5f, 6.2f, 4.8f), rotationDeg = Vec3(-35f, 38f, 0f)),
            lightData = LightData(type = LightType.DIRECTIONAL, colorArgb = 0xFFFFF8EEL, intensity = 1.35f)
        )
        val baseCamera = SceneObject(
            id = camId,
            name = "Camera",
            type = SceneObjectType.CAMERA,
            collectionId = "col_default",
            transform = Transform(position = Vec3(4.2f, 3.0f, 4.8f), rotationDeg = Vec3(-22f, 40f, 0f)),
            cameraData = CameraData(isOrthographic = false, fovDeg = 42f, focalLengthMm = 38f)
        )

        val scene = when (template) {
            ProjectTemplate.DEFAULT_CUBE -> SceneState.defaultScene().copy(
                projectId = UUID.randomUUID().toString(),
                projectName = name
            )
            ProjectTemplate.SCULPT_SPHERE -> {
                val sphereId = "obj_sculpt_sphere"
                val sphere = SceneObject(
                    id = sphereId,
                    name = "Esfera Base",
                    type = SceneObjectType.MESH,
                    collectionId = "col_default",
                    transform = Transform(position = Vec3(0f, 0f, 0f)),
                    mesh = Primitives.create(PrimitiveType.UV_SPHERE, PrimitiveParams(size = 2.0f, segments = 28)),
                    materialId = defaultMats.getOrNull(1)?.id ?: defaultMatId
                )
                SceneState(
                    projectId = UUID.randomUUID().toString(),
                    projectName = name,
                    objects = listOf(sphere, baseLight, baseCamera),
                    materials = defaultMats,
                    selectedObjectIds = setOf(sphereId),
                    activeObjectId = sphereId,
                    activeCameraObjectId = camId
                )
            }
            ProjectTemplate.RENDER_STUDIO -> {
                val floorId = "obj_studio_floor"
                val heroId = "obj_studio_sphere"
                val accentId = "obj_studio_cube"
                val fillLightId = "obj_light_fill"
                val floor = SceneObject(
                    id = floorId,
                    name = "Base",
                    type = SceneObjectType.MESH,
                    collectionId = "col_default",
                    transform = Transform(position = Vec3(0f, -1.0f, 0f)),
                    mesh = Primitives.create(PrimitiveType.PLANE, PrimitiveParams(size = 8.0f)),
                    materialId = defaultMatId
                )
                val hero = SceneObject(
                    id = heroId,
                    name = "Esfera Principal",
                    type = SceneObjectType.MESH,
                    collectionId = "col_default",
                    transform = Transform(position = Vec3(-0.6f, 0.0f, 0.0f)),
                    mesh = Primitives.create(PrimitiveType.UV_SPHERE, PrimitiveParams(size = 2.0f, segments = 28)),
                    materialId = defaultMats.getOrNull(2)?.id ?: defaultMatId
                )
                val accent = SceneObject(
                    id = accentId,
                    name = "Bloco",
                    type = SceneObjectType.MESH,
                    collectionId = "col_default",
                    transform = Transform(position = Vec3(1.5f, -0.25f, -0.4f), rotationDeg = Vec3(0f, 28f, 0f)),
                    mesh = Primitives.create(PrimitiveType.CUBE, PrimitiveParams(size = 1.5f)),
                    materialId = defaultMats.getOrNull(3)?.id ?: defaultMatId
                )
                val fillLight = SceneObject(
                    id = fillLightId,
                    name = "Luz de Preenchimento",
                    type = SceneObjectType.LIGHT,
                    collectionId = "col_default",
                    transform = Transform(position = Vec3(-4.2f, 3.4f, 3.2f)),
                    lightData = LightData(type = LightType.POINT, colorArgb = 0xFFDCE8FFL, intensity = 0.85f)
                )
                SceneState(
                    projectId = UUID.randomUUID().toString(),
                    projectName = name,
                    objects = listOf(floor, hero, accent, baseLight, fillLight, baseCamera),
                    materials = defaultMats,
                    selectedObjectIds = setOf(heroId),
                    activeObjectId = heroId,
                    activeCameraObjectId = camId
                )
            }
            ProjectTemplate.ROBLOX_ANIMATION -> {
                val rig = com.example.animation.RobloxRig.createObjects(defaultMatId)
                SceneState(
                    projectId = UUID.randomUUID().toString(),
                    projectName = name,
                    objects = rig + listOf(baseLight, baseCamera),
                    materials = defaultMats,
                    selectedObjectIds = setOfNotNull(rig.firstOrNull()?.id),
                    activeObjectId = rig.firstOrNull()?.id,
                    activeCameraObjectId = camId
                )
            }
        }

        _uiState.update { state ->
            val nextSettings = if (template == ProjectTemplate.SCULPT_SPHERE) {
                state.settings.copy(shadingMode = ShadingMode.CLAY)
            } else {
                state.settings.copy(shadingMode = ShadingMode.MATERIAL)
            }
            state.copy(
                scene = scene,
                activeScreen = template.targetScreen,
                settings = nextSettings,
                camera = OrbitCameraState(),
                canUndo = false,
                canRedo = false,
                undoHistory = emptyList(),
                recoveryAvailable = false
            )
        }
        showStatus("Projeto criado: ${scene.projectName}")
    }

    fun saveCurrentProject() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.saveProject(_uiState.value.scene) }
            showStatus("Projeto salvo localmente")
        }
    }

    fun saveProjectAs(newName: String) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repository.saveAsNew(_uiState.value.scene, newName.ifBlank { "Cópia" }) }
            _uiState.update { it.copy(scene = saved) }
            showStatus("Salvo como: ${saved.projectName}")
        }
    }

    fun openProject(id: String) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { repository.openProject(id) } ?: return@launch
            history.clear()
            _uiState.update { it.copy(scene = loaded, canUndo = false, canRedo = false, undoHistory = emptyList()) }
            showStatus("Aberto: ${loaded.projectName}")
        }
    }

    fun recoverAutosave() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { repository.loadAutosave() } ?: return@launch
            _uiState.update { it.copy(scene = loaded, recoveryAvailable = false) }
            showStatus("Projeto recuperado do salvamento automático")
        }
    }

    fun dismissRecovery() {
        _uiState.update { it.copy(recoveryAvailable = false) }
    }

    fun renameProject(id: String, name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.renameProject(id, name) }
            if (id == _uiState.value.scene.projectId) {
                updateSceneSilently { it.copy(projectName = name) }
            }
        }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch { withContext(Dispatchers.IO) { repository.duplicate(id) } }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch { withContext(Dispatchers.IO) { repository.deleteProject(id) } }
    }

    // ---- Import / Export ----
    fun exportToUri(uri: Uri, format: ExportFormat, scaleFactor: Float = 1f, optimizeForRoblox: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val scene = _uiState.value.scene
                    val bytes: ByteArray = when (format) {
                        ExportFormat.OBJ -> MeshIO.exportOBJ(scene, scaleFactor).toByteArray(Charsets.UTF_8)
                        ExportFormat.STL -> MeshIO.exportSTLBinary(scene, scaleFactor)
                        ExportFormat.GLTF -> MeshIO.exportGLTFJson(scene, scaleFactor).toByteArray(Charsets.UTF_8)
                        ExportFormat.GLB -> MeshIO.exportGLB(scene, scaleFactor, optimizeForRoblox, decimationGrid = 0.14f)
                        ExportFormat.F3D -> F3DSerializer.encode(scene).toByteArray(Charsets.UTF_8)
                        ExportFormat.RBXMX -> com.example.animation.RobloxRig.exportKeyframeSequence(scene).toByteArray(Charsets.UTF_8)
                    }
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(bytes)
                        os.flush()
                    } ?: error("Cannot open stream")
                    true
                }.getOrDefault(false)
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (ok) "Exportado ${format.extension.uppercase()} com sucesso" else "Erro ao exportar arquivo"
                )
            }
        }
    }

    /** Centres an imported model on the floor at about 2 units, whatever its original unit was. */
    private fun fitImported(mesh: com.example.geometry.EditableMesh): com.example.geometry.EditableMesh {
        if (mesh.vertexCount == 0) return mesh
        val (min, max) = mesh.computeBoundingBox()
        val largest = maxOf(max.x - min.x, max.y - min.y, max.z - min.z)
        if (largest <= 0f) return mesh
        val pivot = Vec3((min.x + max.x) * 0.5f, min.y, (min.z + max.z) * 0.5f)
        return mesh.withVersionBump(vertices = mesh.vertices.map { (it - pivot) * (2f / largest) })
    }

    fun importFromUri(uri: Uri, fileNameHint: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ext = fileNameHint.substringAfterLast('.', "").lowercase()
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching "Não foi possível ler o arquivo"
                    when (ext) {
                        "f3d", "json" -> {
                            val decoded = F3DSerializer.decode(String(bytes, Charsets.UTF_8))
                            _uiState.update { it.copy(scene = decoded) }
                            "Projeto ${decoded.projectName} carregado"
                        }
                        "obj" -> {
                            val mesh = fitImported(MeshIO.importOBJ(String(bytes, Charsets.UTF_8)))
                            val obj = SceneObject(name = fileNameHint.substringBeforeLast('.'), type = SceneObjectType.MESH, mesh = mesh)
                            commitScene("Importar OBJ") { it.copy(objects = it.objects + obj, activeObjectId = obj.id, selectedObjectIds = setOf(obj.id)) }
                            "OBJ importado (${mesh.vertexCount} vértices)"
                        }
                        "stl" -> {
                            val mesh = fitImported(MeshIO.importSTL(bytes))
                            val obj = SceneObject(name = fileNameHint.substringBeforeLast('.'), type = SceneObjectType.MESH, mesh = mesh)
                            commitScene("Importar STL") { it.copy(objects = it.objects + obj, activeObjectId = obj.id, selectedObjectIds = setOf(obj.id)) }
                            "STL importado (${mesh.triangleCount} triângulos)"
                        }
                        "glb", "gltf" -> {
                            val mesh = fitImported(MeshIO.importGLBOrGLTF(bytes) ?: return@runCatching "Formato glTF inválido")
                            val obj = SceneObject(name = fileNameHint.substringBeforeLast('.'), type = SceneObjectType.MESH, mesh = mesh)
                            commitScene("Importar ${ext.uppercase()}") { it.copy(objects = it.objects + obj, activeObjectId = obj.id, selectedObjectIds = setOf(obj.id)) }
                            "${ext.uppercase()} importado (${mesh.triangleCount} triângulos)"
                        }
                        else -> {
                            // Try OBJ fallback for unknown extension
                            val mesh = fitImported(MeshIO.importOBJ(String(bytes, Charsets.UTF_8)))
                            if (mesh.vertexCount > 0) {
                                val obj = SceneObject(name = "Modelo_Importado", type = SceneObjectType.MESH, mesh = mesh)
                                commitScene("Importar modelo") { it.copy(objects = it.objects + obj, activeObjectId = obj.id, selectedObjectIds = setOf(obj.id)) }
                                "Modelo importado (${mesh.vertexCount} vértices)"
                            } else "Formato não suportado (use .obj, .stl, .gltf, .glb ou .f3d)"
                        }
                    }
                }.getOrElse { "Erro ao importar: ${it.localizedMessage ?: "desconhecido"}" }
            }
            _uiState.update { it.copy(isBusy = false, statusMessage = msg) }
        }
    }

    fun exportRenderBitmap(uri: Uri) {
        val bmp = _uiState.value.lastRenderBitmap ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                        bmp.compress(Bitmap.CompressFormat.PNG, 95, it)
                    } != null
                }.getOrDefault(false)
            }
            showStatus(if (ok) "Imagem renderizada salva em PNG" else "Erro ao salvar imagem")
        }
    }

    override fun onCleared() {
        playbackJob?.cancel()
        mcpController.shutdown()
        super.onCleared()
    }
}
