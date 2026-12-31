package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.animation.KeyframeProperty
import com.example.core.EditMode
import com.example.core.EditorSettings
import com.example.core.GizmoHandle
import com.example.core.GizmoMath
import com.example.core.Mat4
import com.example.core.MatcapPreset
import com.example.core.ShadingMode
import com.example.core.Transform
import com.example.core.TransformAxis
import com.example.core.TransformPivot
import com.example.core.TransformTool
import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.Primitives
import com.example.geometry.RenderBufferData
import com.example.materials.MaterialData
import com.example.materials.ProceduralTextureType
import com.example.materials.TextureGenerator
import com.example.scene.LightType
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ViewportRenderSnapshot(
    val scene: SceneState,
    val camera: OrbitCameraState,
    val settings: EditorSettings,
    val tool: TransformTool,
    val editMode: EditMode,
    val isSculptMode: Boolean = false,
    val cursor3D: Vec3 = Vec3.ZERO,
    val includeLighting: Boolean = true,
    val activeGizmoHandle: GizmoHandle = GizmoHandle.NONE
)

class ViewportGLRenderer(private val context: Context) : GLSurfaceView.Renderer {

    @Volatile var snapshot: ViewportRenderSnapshot? = null
    @Volatile var activeViewportWidth: Int = 1
    @Volatile var activeViewportHeight: Int = 1

    private var captureCallback: ((Bitmap?) -> Unit)? = null
    @Volatile private var captureRequested = false

    private var meshProg = 0
    private var lineProg = 0
    private var bgProg = 0

    // Cached static geometry buffers (zero per-frame allocations)
    private lateinit var bgQuadBuffer: FloatBuffer
    private lateinit var gridLineBuffer: FloatBuffer
    private var gridLineVertexCount = 0
    private lateinit var xAxisBuffer: FloatBuffer
    private lateinit var yAxisBuffer: FloatBuffer
    private lateinit var zAxisBuffer: FloatBuffer
    private lateinit var shadowDiscBuffer: FloatBuffer
    private var shadowDiscVertexCount = 0
    private lateinit var originDotBuffer: FloatBuffer
    private lateinit var cursorCrossBuffer: FloatBuffer

    private lateinit var arrowShaftX: FloatBuffer
    private lateinit var arrowShaftY: FloatBuffer
    private lateinit var arrowShaftZ: FloatBuffer
    private lateinit var arrowConeX: FloatBuffer
    private lateinit var arrowConeY: FloatBuffer
    private lateinit var arrowConeZ: FloatBuffer
    private var arrowConeCount = 0
    private lateinit var scaleBoxX: FloatBuffer
    private lateinit var scaleBoxY: FloatBuffer
    private lateinit var scaleBoxZ: FloatBuffer
    private lateinit var ringX: FloatBuffer
    private lateinit var ringY: FloatBuffer
    private lateinit var ringZ: FloatBuffer
    private var ringCount = 0

    private data class MeshGLCache(
        val version: Int,
        val uvKey: String,
        val posBuf: FloatBuffer,
        val nrmBuf: FloatBuffer,
        val uvBuf: FloatBuffer,
        val maskBuf: FloatBuffer,
        val lineBuf: FloatBuffer,
        val triVertCount: Int,
        val lineVertCount: Int
    )

    private val meshCache = ConcurrentHashMap<String, MeshGLCache>()
    private val textureCache = ConcurrentHashMap<String, Int>()
    private var lightMarkerBuf: FloatBuffer? = null
    private var lightMarkerCount = 0

    private val mvpMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(9)
    private val viewMat3 = FloatArray(9)

    fun requestFrameCapture(onCaptured: (Bitmap?) -> Unit) {
        captureCallback = onCaptured
        captureRequested = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.19f, 0.19f, 0.19f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        meshProg = GLShaders.compileProgram("mesh", GLShaders.MESH_VERTEX, GLShaders.MESH_FRAGMENT)
        lineProg = GLShaders.compileProgram("line", GLShaders.LINE_VERTEX, GLShaders.LINE_FRAGMENT)
        bgProg = GLShaders.compileProgram("bg", GLShaders.BG_VERTEX, GLShaders.BG_FRAGMENT)

        meshCache.clear()
        textureCache.clear()
        buildStaticBuffers()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        activeViewportWidth = width.coerceAtLeast(1)
        activeViewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, activeViewportWidth, activeViewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val snap = snapshot ?: return
        val w = activeViewportWidth
        val h = activeViewportHeight
        GLES20.glViewport(0, 0, w, h)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        drawBackdrop(snap.settings.shadingMode)

        val cam = snap.camera
        val view = cam.viewMatrix()
        val proj = cam.projectionMatrix(w.toFloat() / h)
        Matrix.multiplyMM(vpMatrix, 0, proj.data, 0, view.data, 0)

        // Extract upper-left 3x3 of view matrix (column-major) for view-space normals (Clay/MatCap)
        val vd = view.data
        viewMat3[0] = vd[0]; viewMat3[1] = vd[1]; viewMat3[2] = vd[2]
        viewMat3[3] = vd[4]; viewMat3[4] = vd[5]; viewMat3[5] = vd[6]
        viewMat3[6] = vd[8]; viewMat3[7] = vd[9]; viewMat3[8] = vd[10]

        if (snap.settings.showOverlays && snap.settings.showGrid) {
            drawGrid(snap.settings.showAxes)
        }

        val scene = snap.scene
        val animFrame = scene.animation.currentFrame.toFloat()

        // Gather up to 4 real scene lights
        val lights = scene.objects
            .filter { it.type == SceneObjectType.LIGHT && it.visible && scene.isCollectionVisible(it.collectionId) }
            .take(4)

        var ambientR = 0.30f; var ambientG = 0.33f; var ambientB = 0.40f
        val lPos = Array(4) { floatArrayOf(0f, 5f, 0f) }
        val lCol = Array(4) { floatArrayOf(1f, 1f, 1f) }
        val lInt = FloatArray(4)
        val lType = IntArray(4)
        var lightCount = 0

        if (!snap.includeLighting) {
            ambientR = 0.92f; ambientG = 0.92f; ambientB = 0.92f
            lightCount = 0
        } else {
            for (lObj in lights) {
                val ld = lObj.lightData ?: continue
                if (ld.type == LightType.AMBIENT) {
                    ambientR += ld.red * ld.intensity * 0.45f
                    ambientG += ld.green * ld.intensity * 0.45f
                    ambientB += ld.blue * ld.intensity * 0.45f
                } else if (lightCount < 4) {
                    val p = lObj.transform.position
                    lPos[lightCount] = floatArrayOf(p.x, p.y, p.z)
                    lCol[lightCount] = floatArrayOf(ld.red, ld.green, ld.blue)
                    lInt[lightCount] = ld.intensity
                    lType[lightCount] = if (ld.type == LightType.DIRECTIONAL) 0 else 1
                    lightCount++
                }
            }
            // Always ensure balanced 2-point studio fill so geometry reads unmistakably 3D
            if (lightCount == 0) {
                lPos[0] = floatArrayOf(5f, 8f, 6f); lCol[0] = floatArrayOf(1f, 0.98f, 0.94f); lInt[0] = 1.25f; lType[0] = 0
                lPos[1] = floatArrayOf(-5f, 3f, -4f); lCol[1] = floatArrayOf(0.62f, 0.78f, 1f); lInt[1] = 0.65f; lType[1] = 0
                lightCount = 2
            } else if (lightCount == 1) {
                lPos[1] = floatArrayOf(-4.5f, 3.2f, -4.0f); lCol[1] = floatArrayOf(0.55f, 0.70f, 0.98f); lInt[1] = 0.55f; lType[1] = 0
                lightCount = 2
            }
        }

        // Ground contact shadows
        if (snap.settings.showShadows) {
            for (obj in scene.objects) {
                if (obj.type != SceneObjectType.MESH || !obj.visible || !scene.isCollectionVisible(obj.collectionId)) continue
                val t = evaluateTransform(obj, scene, animFrame)
                drawContactShadow(t.position, t.scale)
            }
        }

        // Draw visible meshes (opaque first, translucent last)
        val meshObjects = scene.objects.filter {
            it.type == SceneObjectType.MESH && it.visible && scene.isCollectionVisible(it.collectionId) && it.mesh != null
        }.sortedByDescending { scene.materialFor(it).opacity }

        // Prune deleted meshes from GL cache
        val activeIds = meshObjects.map { it.id }.toSet()
        meshCache.keys.retainAll(activeIds)

        for (obj in meshObjects) {
            val mesh = obj.evaluatedMesh ?: continue
            val mat = scene.materialFor(obj)
            val animTransform = evaluateTransform(obj, scene, animFrame)
            val model = animTransform.toMatrix()
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model.data, 0)
            computeNormalMatrix(model, normalMatrix)

            val isSelected = obj.id in scene.selectedObjectIds
            val cache = getOrBuildMeshCache(obj.id, mesh, mat.uvScale.x, mat.uvScale.y, mat.uvOffset.x, mat.uvOffset.y)
            val texId = resolveTextureId(mat.id, mat.textureType, mat.customTextureUri)

            val isWireframeOnly = snap.settings.shadingMode == ShadingMode.WIREFRAME
            val effectiveMat = if (snap.settings.xRayMode && !isWireframeOnly) {
                mat.copy(opacity = mat.opacity.coerceAtMost(0.32f))
            } else mat
            if (!isWireframeOnly) {
                drawMesh(
                    cache = cache,
                    modelMatrix = model.data,
                    nrmMat = normalMatrix,
                    viewPos = cam.eyePosition,
                    mat = effectiveMat,
                    texId = texId,
                    ambient = floatArrayOf(ambientR, ambientG, ambientB),
                    lightCount = lightCount,
                    lPos = lPos,
                    lCol = lCol,
                    lInt = lInt,
                    lType = lType,
                    selected = isSelected,
                    shadingMode = snap.settings.shadingMode,
                    matcapPreset = snap.settings.matcapPreset
                )
            }

            // Crisp Blender Orange selection outline / wireframe edges
            val showEdges = isWireframeOnly || snap.settings.xRayMode || snap.settings.showWireframe || (snap.settings.showOverlays && !snap.isSculptMode && (isSelected || snap.editMode != EditMode.OBJECT))
            if (showEdges) {
                val color = when {
                    isSelected && !snap.isSculptMode -> floatArrayOf(0.95f, 0.50f, 0.08f, 1.0f) // Blender Orange
                    isWireframeOnly -> floatArrayOf(0.76f, 0.78f, 0.82f, 0.85f)
                    snap.settings.xRayMode -> floatArrayOf(0.72f, 0.76f, 0.82f, 0.65f)
                    else -> floatArrayOf(0.18f, 0.22f, 0.28f, if (snap.isSculptMode) 0.36f else 0.52f)
                }
                val lineW = when {
                    isSelected && !snap.isSculptMode -> 3.0f
                    isWireframeOnly -> 1.4f
                    else -> 1.0f
                }
                drawLines(cache.lineBuf, cache.lineVertCount, mvpMatrix, color, lineW)
            }

            if (isSelected && snap.editMode != EditMode.OBJECT && !snap.isSculptMode) {
                obj.mesh?.let { sourceMesh -> drawSubElementOverlay(sourceMesh, snap.editMode, mvpMatrix) }
            }
        }

        if (snap.settings.showOverlays && !captureRequested) {
            drawSceneHelpers(scene)
            if (snap.settings.showCursor3D) {
                draw3DCursor(snap.cursor3D, cam.eyePosition.distanceTo(snap.cursor3D))
            }
        }

        if (!snap.isSculptMode && snap.settings.showGizmo && snap.settings.gizmoOptions.showActiveTools && !captureRequested) {
            val active = scene.activeObject
            if (active != null && active.visible && scene.isCollectionVisible(active.collectionId)) {
                val animTransform = evaluateTransform(active, scene, animFrame)
                val center = computeGizmoCenter(active, animTransform, snap.editMode, snap.settings.transformPivot, snap.cursor3D)
                val gizmoScale = GizmoMath.computeGizmoScale(cam.eyePosition.distanceTo(center))
                val opt = snap.settings.gizmoOptions
                val showMove = opt.showMove || snap.tool == TransformTool.MOVE || snap.tool == TransformTool.TRANSFORM
                val showRotate = opt.showRotate || snap.tool == TransformTool.ROTATE || snap.tool == TransformTool.TRANSFORM
                val showScale = opt.showScale || snap.tool == TransformTool.SCALE || snap.tool == TransformTool.TRANSFORM
                if (showMove || showRotate || showScale) {
                    val selNormal = active.mesh?.selectedFaces?.firstOrNull()?.let { active.mesh.faces.getOrNull(it)?.normal(active.mesh.vertices) }
                    val basis = GizmoMath.computeBasis(snap.settings.transformOrientation, animTransform.toRotationMatrix(), selNormal)
                    val basisMat = GizmoMath.basisToMatrix(basis.first, basis.second, basis.third)
                    drawTransformGizmo(
                        center = center,
                        scale = gizmoScale,
                        basisMatrix = basisMat,
                        showMove = showMove,
                        showRotate = showRotate,
                        showScale = showScale,
                        activeHandle = snap.activeGizmoHandle,
                        viewMatrix = view
                    )
                }
            }
        }

        if (captureRequested) {
            captureRequested = false
            val bmp = readPixelsToBitmap(w, h)
            val cb = captureCallback
            captureCallback = null
            cb?.invoke(bmp)
        }
    }

    /** Inverse-transpose upper 3x3 for accurate lighting normals under non-uniform scale. */
    private fun computeNormalMatrix(model: Mat4, out: FloatArray) {
        val inv = model.inverted()
        if (inv != null) {
            val m = inv.data
            // Transpose of inverse upper-left 3x3 (column-major)
            out[0] = m[0]; out[1] = m[4]; out[2] = m[8]
            out[3] = m[1]; out[4] = m[5]; out[5] = m[9]
            out[6] = m[2]; out[7] = m[6]; out[8] = m[10]
        } else {
            val m = model.data
            out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
            out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
            out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
        }
    }

    private fun evaluateTransform(obj: SceneObject, scene: SceneState, frame: Float): Transform {
        if (!scene.animation.hasKeyframes(obj.id)) return obj.transform
        val pos = scene.animation.evaluateVec3(obj.id, KeyframeProperty.POSITION, frame, obj.transform.position)
        val rot = scene.animation.evaluateVec3(obj.id, KeyframeProperty.ROTATION, frame, obj.transform.rotationDeg)
        val scl = scene.animation.evaluateVec3(obj.id, KeyframeProperty.SCALE, frame, obj.transform.scale)
        return obj.transform.copy(position = pos, rotationDeg = rot, scale = scl)
    }

    private fun drawBackdrop(shadingMode: ShadingMode) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(bgProg)
        val posLoc = GLES20.glGetAttribLocation(bgProg, "aPos")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, bgQuadBuffer)
        // Authentic neutral dark-grey Blender viewport gradient
        GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uTopColor"), 0.145f, 0.145f, 0.148f)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uMidColor"), 0.185f, 0.185f, 0.188f)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uBottomColor"), 0.125f, 0.125f, 0.128f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawGrid(showAxes: Boolean) {
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, vpMatrix, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 1f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 16f)

        GLES20.glLineWidth(1.0f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.34f, 0.34f, 0.36f, 0.45f)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, gridLineBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, gridLineVertexCount)

        if (showAxes) {
            GLES20.glLineWidth(2.2f)
            // X Axis (Red)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.94f, 0.26f, 0.28f, 0.95f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, xAxisBuffer)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)

            // Horizontal depth axis (Green)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.22f, 0.82f, 0.34f, 0.95f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, zAxisBuffer)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)

            // Vertical axis (Blue)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.23f, 0.51f, 0.97f, 0.80f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, yAxisBuffer)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        }
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun drawContactShadow(pos: Vec3, scale: Vec3) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, pos.x - 0.12f, 0.006f, pos.z - 0.12f)
        Matrix.scaleM(model, 0, 1.05f * scale.x.coerceAtLeast(0.25f), 1f, 1.05f * scale.z.coerceAtLeast(0.25f))
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)

        GLES20.glDepthMask(false)
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 1f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.02f, 0.03f, 0.05f, 0.42f)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, shadowDiscBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, shadowDiscVertexCount)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDepthMask(true)
    }

    private fun drawMesh(
        cache: MeshGLCache,
        modelMatrix: FloatArray,
        nrmMat: FloatArray,
        viewPos: Vec3,
        mat: MaterialData,
        texId: Int?,
        ambient: FloatArray,
        lightCount: Int,
        lPos: Array<FloatArray>,
        lCol: Array<FloatArray>,
        lInt: FloatArray,
        lType: IntArray,
        selected: Boolean,
        shadingMode: ShadingMode,
        matcapPreset: MatcapPreset
    ) {
        GLES20.glUseProgram(meshProg)
        val posLoc = GLES20.glGetAttribLocation(meshProg, "aPos")
        val nrmLoc = GLES20.glGetAttribLocation(meshProg, "aNormal")
        val uvLoc = GLES20.glGetAttribLocation(meshProg, "aUV")
        val maskLoc = GLES20.glGetAttribLocation(meshProg, "aMask")

        val modeInt = when (shadingMode) {
            ShadingMode.MATERIAL -> 0
            ShadingMode.CLAY -> 1
            ShadingMode.MATCAP -> 2
            ShadingMode.SOLID, ShadingMode.WIREFRAME -> 3
        }
        val mcBase = hexToRgb(matcapPreset.baseHex)
        val mcHigh = hexToRgb(matcapPreset.highlightHex)
        val mcShad = hexToRgb(matcapPreset.shadowHex)

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProg, "uMVP"), 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProg, "uModel"), 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix3fv(GLES20.glGetUniformLocation(meshProg, "uNormalMatrix"), 1, false, nrmMat, 0)
        GLES20.glUniformMatrix3fv(GLES20.glGetUniformLocation(meshProg, "uViewMatrix3"), 1, false, viewMat3, 0)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uShadingMode"), modeInt)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uMatcapBase"), mcBase[0], mcBase[1], mcBase[2])
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uMatcapHighlight"), mcHigh[0], mcHigh[1], mcHigh[2])
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uMatcapShadow"), mcShad[0], mcShad[1], mcShad[2])
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uBaseColor"), mat.red, mat.green, mat.blue)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProg, "uRoughness"), mat.roughness)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProg, "uMetallic"), mat.metallic)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProg, "uOpacity"), mat.opacity)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProg, "uEmissive"), mat.emissiveStrength)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uViewPos"), viewPos.x, viewPos.y, viewPos.z)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uAmbientColor"), ambient[0], ambient[1], ambient[2])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uLightCount"), lightCount)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uSelected"), if (selected) 1 else 0)

        for (i in 0..3) {
            GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uLightPos$i"), lPos[i][0], lPos[i][1], lPos[i][2])
            GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProg, "uLightColor$i"), lCol[i][0], lCol[i][1], lCol[i][2])
            GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProg, "uLightInt$i"), lInt[i])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uLightType$i"), lType[i])
        }

        if (texId != null && texId != 0 && modeInt == 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uTexture"), 0)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uHasTexture"), 1)
        } else {
            GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProg, "uHasTexture"), 0)
        }

        val isTranslucent = modeInt == 0 && mat.opacity < 0.99f
        if (isTranslucent) GLES20.glDepthMask(false)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glEnableVertexAttribArray(nrmLoc)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, cache.posBuf)
        GLES20.glVertexAttribPointer(nrmLoc, 3, GLES20.GL_FLOAT, false, 0, cache.nrmBuf)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, cache.uvBuf)
        if (maskLoc >= 0) {
            GLES20.glEnableVertexAttribArray(maskLoc)
            GLES20.glVertexAttribPointer(maskLoc, 1, GLES20.GL_FLOAT, false, 0, cache.maskBuf)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, cache.triVertCount)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(nrmLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)
        if (maskLoc >= 0) GLES20.glDisableVertexAttribArray(maskLoc)
        if (isTranslucent) GLES20.glDepthMask(true)
    }

    private fun hexToRgb(hex: Long): FloatArray = floatArrayOf(
        ((hex shr 16) and 0xFF) / 255f,
        ((hex shr 8) and 0xFF) / 255f,
        (hex and 0xFF) / 255f
    )

    private fun drawLines(buf: FloatBuffer, count: Int, mvp: FloatArray, rgba: FloatArray, width: Float) {
        GLES20.glUseProgram(lineProg)
        GLES20.glLineWidth(width)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 1f)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, rgba, 0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, buf)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, count)
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun drawSubElementOverlay(mesh: EditableMesh, mode: EditMode, mvp: FloatArray) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 12f)
        GLES20.glEnableVertexAttribArray(posLoc)

        when (mode) {
            EditMode.VERTEX -> {
                val all = FloatArray(mesh.vertexCount * 3)
                mesh.vertices.forEachIndexed { i, v ->
                    all[i * 3] = v.x; all[i * 3 + 1] = v.y; all[i * 3 + 2] = v.z
                }
                GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.85f, 0.9f, 1f, 0.9f)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, toFloatBuffer(all))
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, mesh.vertexCount)

                if (mesh.selectedVertices.isNotEmpty()) {
                    val sel = FloatArray(mesh.selectedVertices.size * 3)
                    mesh.selectedVertices.forEachIndexed { i, vi ->
                        val v = mesh.vertices[vi]
                        sel[i * 3] = v.x; sel[i * 3 + 1] = v.y; sel[i * 3 + 2] = v.z
                    }
                    GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 16f)
                    GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 1f, 0.58f, 0.1f, 1f)
                    GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, toFloatBuffer(sel))
                    GLES20.glDrawArrays(GLES20.GL_POINTS, 0, mesh.selectedVertices.size)
                }
            }
            EditMode.EDGE -> {
                if (mesh.selectedEdges.isNotEmpty()) {
                    val arr = FloatArray(mesh.selectedEdges.size * 6)
                    mesh.selectedEdges.forEachIndexed { i, e ->
                        val a = mesh.vertices[e.a]; val b = mesh.vertices[e.b]
                        arr[i * 6] = a.x; arr[i * 6 + 1] = a.y; arr[i * 6 + 2] = a.z
                        arr[i * 6 + 3] = b.x; arr[i * 6 + 4] = b.y; arr[i * 6 + 5] = b.z
                    }
                    GLES20.glLineWidth(5f)
                    GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 1f, 0.62f, 0.12f, 1f)
                    GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, toFloatBuffer(arr))
                    GLES20.glDrawArrays(GLES20.GL_LINES, 0, mesh.selectedEdges.size * 2)
                }
            }
            EditMode.FACE -> {
                for (fi in mesh.selectedFaces) {
                    val f = mesh.faces.getOrNull(fi) ?: continue
                    if (f.vertexIndices.size < 3) continue
                    val arr = FloatArray((f.vertexIndices.size - 2) * 9)
                    var idx = 0
                    for (i in 1 until f.vertexIndices.size - 1) {
                        val v0 = mesh.vertices[f.vertexIndices[0]]
                        val v1 = mesh.vertices[f.vertexIndices[i]]
                        val v2 = mesh.vertices[f.vertexIndices[i + 1]]
                        arr[idx++] = v0.x; arr[idx++] = v0.y; arr[idx++] = v0.z
                        arr[idx++] = v1.x; arr[idx++] = v1.y; arr[idx++] = v1.z
                        arr[idx++] = v2.x; arr[idx++] = v2.y; arr[idx++] = v2.z
                    }
                    GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 1f, 0.58f, 0.14f, 0.45f)
                    GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, toFloatBuffer(arr))
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, (f.vertexIndices.size - 2) * 3)
                }
            }
            EditMode.OBJECT -> {}
        }
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawTransformGizmo(
        center: Vec3,
        scale: Float,
        basisMatrix: Mat4,
        showMove: Boolean,
        showRotate: Boolean,
        showScale: Boolean,
        activeHandle: GizmoHandle,
        viewMatrix: Mat4
    ) {
        val model = (Mat4.translation(center.x, center.y, center.z) * basisMatrix * Mat4.scaling(scale, scale, scale)).data
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        val mvpLoc = GLES20.glGetUniformLocation(lineProg, "uMVP")
        val colorLoc = GLES20.glGetUniformLocation(lineProg, "uColor")
        val ptLoc = GLES20.glGetUniformLocation(lineProg, "uPointSize")
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(ptLoc, 12f)
        GLES20.glEnableVertexAttribArray(posLoc)

        fun axisColor(axis: TransformAxis, modeMatches: Boolean): FloatArray {
            val isHighlighted = modeMatches && activeHandle.axis == axis
            val isDimmed = activeHandle != GizmoHandle.NONE && !isHighlighted
            val alpha = if (isDimmed) 0.30f else 1.0f
            return when {
                isHighlighted -> floatArrayOf(1.0f, 0.96f, 0.45f, 1.0f) // Bright active feedback
                axis == TransformAxis.X -> floatArrayOf(0.96f, 0.24f, 0.24f, alpha)
                axis == TransformAxis.Y -> floatArrayOf(0.18f, 0.90f, 0.32f, alpha)
                else -> floatArrayOf(0.22f, 0.56f, 1.0f, alpha)
            }
        }

        // Subtle outer screen-facing ring (like Blender B/C/D gizmos)
        if (showRotate || showScale) {
            val vd = viewMatrix.data
            val camRight = Vec3(vd[0], vd[4], vd[8]).normalized()
            val camUp = Vec3(vd[1], vd[5], vd[9]).normalized()
            val camFwd = Vec3(vd[2], vd[6], vd[10]).normalized()
            val outerScale = scale * (if (showRotate && (showMove || showScale)) 1.24f else 1.12f)
            val screenBasis = GizmoMath.basisToMatrix(camRight, camUp, camFwd)
            val outerModel = (Mat4.translation(center.x, center.y, center.z) * screenBasis * Mat4.scaling(outerScale, outerScale, outerScale)).data
            val outerMvp = FloatArray(16)
            Matrix.multiplyMM(outerMvp, 0, vpMatrix, 0, outerModel, 0)
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, outerMvp, 0)
            GLES20.glLineWidth(2.0f)
            GLES20.glUniform4f(colorLoc, 0.85f, 0.85f, 0.88f, 0.38f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringZ)
            GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
        }

        // Rotation rings (enlarged slightly in combined mode so arrows stay cleanly inside)
        if (showRotate) {
            val ringScaleFactor = if (showMove || showScale) 1.18f else 1.0f
            val rMvp = if (ringScaleFactor != 1.0f) {
                val rModel = (Mat4.translation(center.x, center.y, center.z) * basisMatrix * Mat4.scaling(scale * ringScaleFactor, scale * ringScaleFactor, scale * ringScaleFactor)).data
                FloatArray(16).also { Matrix.multiplyMM(it, 0, vpMatrix, 0, rModel, 0) }
            } else mvp
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, rMvp, 0)

            val rMode = activeHandle.mode == com.example.core.GizmoMode.ROTATE
            GLES20.glLineWidth(if (rMode && activeHandle.axis == TransformAxis.X) 6.5f else 4.2f)
            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.X, rMode), 0)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringX)
            GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)

            GLES20.glLineWidth(if (rMode && activeHandle.axis == TransformAxis.Y) 6.5f else 4.2f)
            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.Y, rMode), 0)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringY)
            GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)

            GLES20.glLineWidth(if (rMode && activeHandle.axis == TransformAxis.Z) 6.5f else 4.2f)
            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.Z, rMode), 0)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringZ)
            GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)

            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
        }

        // Move arrows
        if (showMove) {
            val mMode = activeHandle.mode == com.example.core.GizmoMode.MOVE
            GLES20.glLineWidth(if (mMode && activeHandle.axis == TransformAxis.X) 8f else 5.5f)
            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.X, mMode), 0)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftX)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowConeX)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, arrowConeCount)

            GLES20.glLineWidth(if (mMode && activeHandle.axis == TransformAxis.Y) 8f else 5.5f)
            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.Y, mMode), 0)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftY)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowConeY)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, arrowConeCount)

            GLES20.glLineWidth(if (mMode && activeHandle.axis == TransformAxis.Z) 8f else 5.5f)
            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.Z, mMode), 0)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftZ)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowConeZ)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, arrowConeCount)
        }

        // Scale boxes (drawn on dedicated shaft when Move is off, or as cube handles at tips when combined)
        if (showScale) {
            val sMode = activeHandle.mode == com.example.core.GizmoMode.SCALE
            GLES20.glUniform1f(ptLoc, if (showMove) 13f else 17f)
            GLES20.glLineWidth(if (sMode) 6.5f else 5f)

            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.X, sMode), 0)
            if (!showMove) {
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftX)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
            }
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, scaleBoxX)
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)

            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.Y, sMode), 0)
            if (!showMove) {
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftY)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
            }
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, scaleBoxY)
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)

            GLES20.glUniform4fv(colorLoc, 1, axisColor(TransformAxis.Z, sMode), 0)
            if (!showMove) {
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftZ)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
            }
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, scaleBoxZ)
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)
        }

        // Crisp center origin circle (matching Blender orange dot)
        GLES20.glUniform1f(ptLoc, 11f)
        GLES20.glUniform4f(colorLoc, 0.96f, 0.58f, 0.14f, 1.0f)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, originDotBuffer)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)

        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    companion object {
        fun computeGizmoCenter(
            active: SceneObject,
            animTransform: Transform,
            editMode: EditMode,
            pivot: TransformPivot,
            cursor3D: Vec3
        ): Vec3 {
            if (pivot == TransformPivot.CURSOR_3D) return cursor3D
            val mesh = active.mesh
            if (active.type == SceneObjectType.MESH && mesh != null) {
                if (editMode != EditMode.OBJECT) {
                    val selVerts = when (editMode) {
                        EditMode.VERTEX -> mesh.selectedVertices
                        EditMode.EDGE -> mesh.selectedEdges.flatMap { listOf(it.a, it.b) }.toSet()
                        EditMode.FACE -> mesh.selectedFaces.flatMap { mesh.faces.getOrNull(it)?.vertexIndices.orEmpty() }.toSet()
                        EditMode.OBJECT -> emptySet()
                    }.filter { it in mesh.vertices.indices }
                    if (selVerts.isNotEmpty()) {
                        var sum = Vec3.ZERO
                        for (i in selVerts) sum += mesh.vertices[i]
                        return animTransform.toMatrix().transformPoint(sum / selVerts.size.toFloat())
                    }
                }
                return animTransform.toMatrix().transformPoint(mesh.computeCenter())
            }
            return animTransform.position
        }
    }

    private fun draw3DCursor(cursorPos: Vec3, distance: Float) {
        val s = (distance * 0.045f).coerceIn(0.14f, 0.9f)
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, cursorPos.x, cursorPos.y, cursorPos.z)
        Matrix.scaleM(model, 0, s, s, s)
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 1f)
        GLES20.glEnableVertexAttribArray(posLoc)

        // Outer red/white ring feel (use horizontal & vertical rings for crisp 3D read)
        GLES20.glLineWidth(2.6f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.96f, 0.25f, 0.25f, 0.95f)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringY)
        GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)

        // Crosshairs extending beyond ring
        GLES20.glLineWidth(2.0f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.96f, 0.96f, 0.96f, 0.95f)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, cursorCrossBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 6)

        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawSceneHelpers(scene: SceneState) {
        val mBuf = lightMarkerBuf ?: return
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 1f)
        GLES20.glEnableVertexAttribArray(posLoc)

        for (obj in scene.objects) {
            if (obj.type == SceneObjectType.MESH || !obj.visible) continue
            val model = FloatArray(16)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, obj.transform.position.x, obj.transform.position.y, obj.transform.position.z)
            Matrix.scaleM(model, 0, 0.24f, 0.24f, 0.24f)
            val mvp = FloatArray(16)
            Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, mvp, 0)
            val isSel = obj.id in scene.selectedObjectIds
            if (obj.type == SceneObjectType.LIGHT) {
                GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 1f, 0.9f, 0.45f, if (isSel) 1f else 0.72f)
            } else {
                GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.55f, 0.78f, 1f, if (isSel) 1f else 0.65f)
            }
            GLES20.glLineWidth(if (isSel) 3f else 1.5f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, mBuf)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, lightMarkerCount)
        }
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun getOrBuildMeshCache(
        objectId: String,
        mesh: EditableMesh,
        uvX: Float,
        uvY: Float,
        offX: Float,
        offY: Float
    ): MeshGLCache {
        val uvKey = "${uvX}_${uvY}_${offX}_${offY}"
        val existing = meshCache[objectId]
        if (existing != null && existing.version == mesh.version && existing.uvKey == uvKey) {
            return existing
        }
        val data: RenderBufferData = mesh.buildRenderBuffers(Vec2(uvX, uvY), Vec2(offX, offY))
        val cache = MeshGLCache(
            version = mesh.version,
            uvKey = uvKey,
            posBuf = toFloatBuffer(data.positions),
            nrmBuf = toFloatBuffer(data.normals),
            uvBuf = toFloatBuffer(data.uvs),
            maskBuf = toFloatBuffer(data.masks),
            lineBuf = toFloatBuffer(data.linePositions),
            triVertCount = data.triangleCount * 3,
            lineVertCount = data.linePositions.size / 3
        )
        meshCache[objectId] = cache
        return cache
    }

    private fun resolveTextureId(materialId: String, type: ProceduralTextureType, customUri: String?): Int? {
        if (type == ProceduralTextureType.NONE) return null
        val key = "${materialId}_${type.name}_${customUri ?: ""}"
        textureCache[key]?.let { return it }

        val bmp: Bitmap? = if (type == ProceduralTextureType.CUSTOM && customUri != null) {
            try {
                val uri = Uri.parse(customUri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxSide / sample > 1024) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } catch (_: Exception) {
                null
            }
        } else {
            TextureGenerator.generate(type, 256)
        }
        if (bmp == null) return null

        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        textureCache[key] = ids[0]
        return ids[0]
    }

    private fun readPixelsToBitmap(width: Int, height: Int): Bitmap? {
        return try {
            val buf = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            buf.rewind()
            bmp.copyPixelsFromBuffer(buf)
            val m = android.graphics.Matrix().apply { postScale(1f, -1f) }
            val flipped = Bitmap.createBitmap(bmp, 0, 0, width, height, m, false)
            bmp.recycle()
            flipped
        } catch (_: Exception) {
            null
        }
    }

    private fun buildStaticBuffers() {
        bgQuadBuffer = toFloatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        originDotBuffer = toFloatBuffer(floatArrayOf(0f, 0f, 0f))

        val half = 16
        val lines = mutableListOf<Float>()
        for (i in -half..half) {
            if (i == 0) continue
            val v = i.toFloat()
            lines.add(v); lines.add(0f); lines.add(-half.toFloat())
            lines.add(v); lines.add(0f); lines.add(half.toFloat())
            lines.add(-half.toFloat()); lines.add(0f); lines.add(v)
            lines.add(half.toFloat()); lines.add(0f); lines.add(v)
        }
        gridLineBuffer = toFloatBuffer(lines.toFloatArray())
        gridLineVertexCount = lines.size / 3

        xAxisBuffer = toFloatBuffer(floatArrayOf(-half.toFloat(), 0.002f, 0f, half.toFloat(), 0.002f, 0f))
        yAxisBuffer = toFloatBuffer(floatArrayOf(0f, 0f, 0f, 0f, half.toFloat() * 0.75f, 0f))
        zAxisBuffer = toFloatBuffer(floatArrayOf(0f, 0.002f, -half.toFloat(), 0f, 0.002f, half.toFloat()))
        cursorCrossBuffer = toFloatBuffer(floatArrayOf(
            -1.45f, 0f, 0f, 1.45f, 0f, 0f,
            0f, -1.45f, 0f, 0f, 1.45f, 0f,
            0f, 0f, -1.45f, 0f, 0f, 1.45f
        ))

        val disc = mutableListOf(0f, 0f, 0f)
        val segs = 28
        for (i in 0..segs) {
            val a = 2.0 * PI * i / segs
            disc.add(cos(a).toFloat() * 1.1f)
            disc.add(0f)
            disc.add(sin(a).toFloat() * 1.1f)
        }
        shadowDiscBuffer = toFloatBuffer(disc.toFloatArray())
        shadowDiscVertexCount = disc.size / 3

        arrowShaftX = toFloatBuffer(floatArrayOf(0f, 0f, 0f, GizmoMath.ARROW_SHAFT_LENGTH, 0f, 0f))
        arrowShaftY = toFloatBuffer(floatArrayOf(0f, 0f, 0f, 0f, GizmoMath.ARROW_SHAFT_LENGTH, 0f))
        arrowShaftZ = toFloatBuffer(floatArrayOf(0f, 0f, 0f, 0f, 0f, GizmoMath.ARROW_SHAFT_LENGTH))

        arrowConeX = buildConeTipBuffer(0)
        arrowConeY = buildConeTipBuffer(1)
        arrowConeZ = buildConeTipBuffer(2)

        scaleBoxX = toFloatBuffer(floatArrayOf(GizmoMath.SCALE_BOX_OFFSET, 0f, 0f))
        scaleBoxY = toFloatBuffer(floatArrayOf(0f, GizmoMath.SCALE_BOX_OFFSET, 0f))
        scaleBoxZ = toFloatBuffer(floatArrayOf(0f, 0f, GizmoMath.SCALE_BOX_OFFSET))

        ringX = buildRingBuffer(0)
        ringY = buildRingBuffer(1)
        ringZ = buildRingBuffer(2)

        val helper = Primitives.createIcosphere(0.9f, 0)
        val hb = helper.buildRenderBuffers()
        lightMarkerBuf = toFloatBuffer(hb.linePositions)
        lightMarkerCount = hb.linePositions.size / 3
    }

    private fun buildConeTipBuffer(axis: Int): FloatBuffer {
        val segs = 14
        val r = 0.12f
        val base = 0.98f
        val tip = GizmoMath.ARROW_CONE_TIP
        val arr = mutableListOf<Float>()
        for (i in 0 until segs) {
            val a0 = 2.0 * PI * i / segs
            val a1 = 2.0 * PI * (i + 1) / segs
            val c0 = cos(a0).toFloat() * r; val s0 = sin(a0).toFloat() * r
            val c1 = cos(a1).toFloat() * r; val s1 = sin(a1).toFloat() * r
            fun pt(along: Float, u: Float, v: Float) {
                when (axis) {
                    0 -> { arr.add(along); arr.add(u); arr.add(v) }
                    1 -> { arr.add(u); arr.add(along); arr.add(v) }
                    else -> { arr.add(u); arr.add(v); arr.add(along) }
                }
            }
            pt(tip, 0f, 0f); pt(base, c0, s0); pt(base, c1, s1)
        }
        arrowConeCount = arr.size / 3
        return toFloatBuffer(arr.toFloatArray())
    }

    private fun buildRingBuffer(axis: Int): FloatBuffer {
        val pts = GizmoMath.ringPoints(axis, GizmoMath.RING_RADIUS, GizmoMath.RING_SEGMENTS)
        val arr = FloatArray(pts.size * 3)
        pts.forEachIndexed { i, p ->
            arr[i * 3] = p.x
            arr[i * 3 + 1] = p.y
            arr[i * 3 + 2] = p.z
        }
        ringCount = pts.size
        return toFloatBuffer(arr)
    }

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }
}
