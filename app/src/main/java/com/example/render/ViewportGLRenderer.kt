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
import com.example.core.Mat4
import com.example.core.MatcapPreset
import com.example.core.ShadingMode
import com.example.core.Transform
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
    val isSculptMode: Boolean = false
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
    private lateinit var zAxisBuffer: FloatBuffer
    private lateinit var shadowDiscBuffer: FloatBuffer
    private var shadowDiscVertexCount = 0
    private lateinit var originDotBuffer: FloatBuffer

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

        if (snap.settings.showGrid) {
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
            val mesh = obj.mesh ?: continue
            val mat = scene.materialFor(obj)
            val animTransform = evaluateTransform(obj, scene, animFrame)
            val model = animTransform.toMatrix()
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model.data, 0)
            computeNormalMatrix(model, normalMatrix)

            val isSelected = obj.id in scene.selectedObjectIds
            val cache = getOrBuildMeshCache(obj.id, mesh, mat.uvScale.x, mat.uvScale.y)
            val texId = resolveTextureId(mat.id, mat.textureType, mat.customTextureUri)

            drawMesh(
                cache = cache,
                modelMatrix = model.data,
                nrmMat = normalMatrix,
                viewPos = cam.eyePosition,
                mat = mat,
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

            // Crisp selection outline / wireframe edges (clean Clay surface in Sculpt unless wireframe toggled)
            val showEdges = snap.settings.showWireframe || (!snap.isSculptMode && (isSelected || snap.editMode != EditMode.OBJECT))
            if (showEdges) {
                val color = if (isSelected && !snap.isSculptMode) floatArrayOf(0.24f, 0.60f, 1.0f, 0.95f)
                else floatArrayOf(0.18f, 0.25f, 0.36f, if (snap.isSculptMode) 0.36f else 0.5f)
                drawLines(cache.lineBuf, cache.lineVertCount, mvpMatrix, color, if (isSelected && !snap.isSculptMode) 2.5f else 1.0f)
            }

            if (isSelected && snap.editMode != EditMode.OBJECT && !snap.isSculptMode) {
                drawSubElementOverlay(mesh, snap.editMode, mvpMatrix)
            }
        }

        if (!captureRequested) {
            drawSceneHelpers(scene)
        }

        if (!snap.isSculptMode && !captureRequested) {
            val active = scene.activeObject
            if (active != null && active.visible && scene.isCollectionVisible(active.collectionId)) {
                val animTransform = evaluateTransform(active, scene, animFrame)
                val center = if (active.type == SceneObjectType.MESH && active.mesh != null) {
                    animTransform.toMatrix().transformPoint(active.mesh.computeCenter())
                } else animTransform.position
                val gizmoScale = (cam.eyePosition.distanceTo(center) * 0.23f).coerceIn(0.45f, 3.5f)
                drawTransformGizmo(center, gizmoScale, snap.tool)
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
        if (shadingMode == ShadingMode.CLAY || shadingMode == ShadingMode.MATCAP) {
            // Subtle neutral studio backdrop inspired by Blender Sculpt Mode
            GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uTopColor"), 0.145f, 0.155f, 0.175f)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uMidColor"), 0.205f, 0.215f, 0.238f)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uBottomColor"), 0.105f, 0.112f, 0.128f)
        } else {
            GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uTopColor"), 0.145f, 0.155f, 0.175f)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uMidColor"), 0.205f, 0.215f, 0.238f)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(bgProg, "uBottomColor"), 0.105f, 0.112f, 0.128f)
        }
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

        GLES20.glLineWidth(1.2f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.36f, 0.43f, 0.56f, 0.44f)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, gridLineBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, gridLineVertexCount)

        if (showAxes) {
            GLES20.glLineWidth(2.4f)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.94f, 0.26f, 0.28f, 0.95f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, xAxisBuffer)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)

            GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.16f, 0.86f, 0.34f, 0.95f)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, zAxisBuffer)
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
            ShadingMode.SOLID -> 3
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

    private fun drawTransformGizmo(center: Vec3, scale: Float, tool: TransformTool) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, center.x, center.y, center.z)
        Matrix.scaleM(model, 0, scale, scale, scale)
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(lineProg)
        val posLoc = GLES20.glGetAttribLocation(lineProg, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProg, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uFadeRadius"), 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 12f)
        GLES20.glEnableVertexAttribArray(posLoc)

        val red = floatArrayOf(0.96f, 0.24f, 0.24f, 1f)
        val green = floatArrayOf(0.16f, 0.90f, 0.30f, 1f)
        val blue = floatArrayOf(0.20f, 0.54f, 1f, 1f)

        when (tool) {
            TransformTool.ROTATE -> {
                GLES20.glLineWidth(4.5f)
                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, red, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringX)
                GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)

                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, green, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringY)
                GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)

                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, blue, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, ringZ)
                GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringCount)
            }
            TransformTool.SCALE -> {
                GLES20.glLineWidth(6f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 16f)
                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, red, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftX)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, scaleBoxX)
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)

                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, green, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftY)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, scaleBoxY)
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)

                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, blue, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftZ)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, scaleBoxZ)
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)
            }
            else -> {
                GLES20.glLineWidth(6f)
                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, red, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftX)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowConeX)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, arrowConeCount)

                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, green, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftY)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowConeY)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, arrowConeCount)

                GLES20.glUniform4fv(GLES20.glGetUniformLocation(lineProg, "uColor"), 1, blue, 0)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowShaftZ)
                GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
                GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, arrowConeZ)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, arrowConeCount)
            }
        }

        // Cached center origin node
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProg, "uPointSize"), 11f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProg, "uColor"), 0.25f, 0.72f, 1f, 0.95f)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, originDotBuffer)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)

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

    private fun getOrBuildMeshCache(objectId: String, mesh: EditableMesh, uvX: Float, uvY: Float): MeshGLCache {
        val uvKey = "${uvX}_${uvY}"
        val existing = meshCache[objectId]
        if (existing != null && existing.version == mesh.version && existing.uvKey == uvKey) {
            return existing
        }
        val data: RenderBufferData = mesh.buildRenderBuffers(Vec2(uvX, uvY))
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
                context.contentResolver.openInputStream(Uri.parse(customUri))?.use {
                    BitmapFactory.decodeStream(it)
                }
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
        zAxisBuffer = toFloatBuffer(floatArrayOf(0f, 0.002f, -half.toFloat(), 0f, 0.002f, half.toFloat()))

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

        arrowShaftX = toFloatBuffer(floatArrayOf(0f, 0f, 0f, 1.05f, 0f, 0f))
        arrowShaftY = toFloatBuffer(floatArrayOf(0f, 0f, 0f, 0f, 1.05f, 0f))
        arrowShaftZ = toFloatBuffer(floatArrayOf(0f, 0f, 0f, 0f, 0f, 1.05f))

        arrowConeX = buildConeTipBuffer(0)
        arrowConeY = buildConeTipBuffer(1)
        arrowConeZ = buildConeTipBuffer(2)

        scaleBoxX = toFloatBuffer(floatArrayOf(1.12f, 0f, 0f))
        scaleBoxY = toFloatBuffer(floatArrayOf(0f, 1.12f, 0f))
        scaleBoxZ = toFloatBuffer(floatArrayOf(0f, 0f, 1.12f))

        ringX = buildRingBuffer(0)
        ringY = buildRingBuffer(1)
        ringZ = buildRingBuffer(2)

        val helper = Primitives.createIcosphere(0.9f, 0)
        val hb = helper.buildRenderBuffers()
        lightMarkerBuf = toFloatBuffer(hb.linePositions)
        lightMarkerCount = hb.linePositions.size / 3
    }

    private fun buildConeTipBuffer(axis: Int): FloatBuffer {
        val segs = 12
        val r = 0.12f
        val base = 0.98f
        val tip = 1.30f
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
        val segs = 40
        val r = 0.98f
        val arr = mutableListOf<Float>()
        for (i in 0 until segs) {
            val a = 2.0 * PI * i / segs
            val c = cos(a).toFloat() * r; val s = sin(a).toFloat() * r
            when (axis) {
                0 -> { arr.add(0f); arr.add(c); arr.add(s) }
                1 -> { arr.add(c); arr.add(0f); arr.add(s) }
                else -> { arr.add(c); arr.add(s); arr.add(0f) }
            }
        }
        ringCount = segs
        return toFloatBuffer(arr.toFloatArray())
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
