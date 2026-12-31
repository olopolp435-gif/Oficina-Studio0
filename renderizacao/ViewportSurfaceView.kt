package com.example.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.GizmoHandle
import com.example.core.GizmoMath
import com.example.core.TransformAxis
import com.example.core.TransformTool
import kotlin.math.hypot

/**
 * Interactive OpenGL ES 2.0 GLSurfaceView with reliable lifecycle (onResume/onPause),
 * 1-finger orbit, 1-finger exact projected 3D gizmo Move/Rotate/Scale/Transform, 1-finger sculpting,
 * 2-finger pinch zoom & pan, and forgiving tap raycast selection.
 */
class InteractiveViewportGLView(context: Context) : GLSurfaceView(context) {
    val renderer = ViewportGLRenderer(context)

    /** While true, a one-finger drag draws a cut line, even when it starts outside the mesh. */
    var cutMode = false
    /** While true, a one-finger drag pans the camera instead of orbiting. */
    var panMode = false
    var onOrbit: ((dx: Float, dy: Float) -> Unit)? = null
    var onPan: ((dx: Float, dy: Float) -> Unit)? = null
    var onZoom: ((scaleFactor: Float) -> Unit)? = null
    var onTap: ((x: Float, y: Float, w: Int, h: Int) -> Unit)? = null
    var onGizmoDrag: ((axis: TransformAxis, dx: Float, dy: Float, w: Int, h: Int) -> Unit)? = null
    var onGizmoDragStart: (() -> Unit)? = null
    var onGizmoDragEnd: (() -> Unit)? = null
    var onGizmoHandleDragStart: ((handle: GizmoHandle, touchX: Float, touchY: Float, w: Int, h: Int) -> Unit)? = null
    var onGizmoHandleDrag: ((handle: GizmoHandle, touchX: Float, touchY: Float, dx: Float, dy: Float, w: Int, h: Int) -> Unit)? = null
    var onSculptStroke: ((x: Float, y: Float, dx: Float, dy: Float, w: Int, h: Int, isFirst: Boolean, pressure: Float) -> Unit)? = null
    var onSculptEnd: (() -> Unit)? = null
    private var smoothX = 0f
    private var smoothY = 0f
    var onBrushCursorChanged: ((x: Float, y: Float, active: Boolean) -> Unit)? = null

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false
    private var isMultiTouch = false
    private var activeGizmoHandle = GizmoHandle.NONE
    private var sculptActive = false
    private var firstSculptEvent = false
    private var lastTwoFingerMidX = 0f
    private var lastTwoFingerMidY = 0f

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            onZoom?.invoke(detector.scaleFactor)
            requestRender()
            return true
        }
    })

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        // 4x anti-aliasing when the GPU offers it, otherwise a plain config.
        setEGLConfigChooser(object : GLSurfaceView.EGLConfigChooser {
            override fun chooseConfig(
                egl: javax.microedition.khronos.egl.EGL10,
                display: javax.microedition.khronos.egl.EGLDisplay
            ): javax.microedition.khronos.egl.EGLConfig {
                // Prefer 24-bit depth buffer for crisp 3D sorting and minimal z-fighting.
                for (depthBits in intArrayOf(24, 16)) {
                    for (samples in intArrayOf(4, 2, 0)) {
                    val attrs = intArrayOf(
                        javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, depthBits,
                        javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
                        javax.microedition.khronos.egl.EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0,
                        javax.microedition.khronos.egl.EGL10.EGL_SAMPLES, samples,
                        javax.microedition.khronos.egl.EGL10.EGL_NONE
                    )
                    val configs = arrayOfNulls<javax.microedition.khronos.egl.EGLConfig>(1)
                    val count = IntArray(1)
                    if (egl.eglChooseConfig(display, attrs, configs, 1, count) && count[0] > 0) return configs[0]!!
                    }
                }
                error("Nenhuma configuração OpenGL ES 2 disponível")
            }
        })
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    private fun readPressure(event: MotionEvent): Float {
        val raw = try {
            event.getPressure(0)
        } catch (_: Exception) {
            1f
        }
        return if (raw.isNaN() || raw <= 0.01f) 1f else raw.coerceIn(0.15f, 1.35f)
    }

    private fun hitsActiveMesh(sx: Float, sy: Float, snap: ViewportRenderSnapshot): Boolean {
        val active = snap.scene.activeObject ?: return false
        val mesh = active.mesh ?: return false
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val ray = snap.camera.screenPointToRay(sx, sy, w, h)
        return mesh.raycast(ray, active.transform.toMatrix()) != null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        val snap = renderer.snapshot

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                lastX = event.x; lastY = event.y
                isDragging = false
                isMultiTouch = false
                sculptActive = false
                activeGizmoHandle = GizmoHandle.NONE

                if (snap?.isSculptMode == true) {
                    if (cutMode || hitsActiveMesh(event.x, event.y, snap)) {
                        sculptActive = true
                        firstSculptEvent = true
                        onBrushCursorChanged?.invoke(event.x, event.y, true)
                    } else {
                        // Touching background orbits camera cleanly with 1 finger
                        onBrushCursorChanged?.invoke(event.x, event.y, false)
                    }
                } else if (snap != null &&
                    snap.settings.showGizmo &&
                    snap.settings.gizmoOptions.showActiveTools &&
                    snap.scene.activeObject != null
                ) {
                    activeGizmoHandle = hitTestGizmoHandle(event.x, event.y, snap)
                    if (activeGizmoHandle != GizmoHandle.NONE) {
                        renderer.snapshot = snap.copy(activeGizmoHandle = activeGizmoHandle)
                        requestRender()
                        onGizmoHandleDragStart?.invoke(activeGizmoHandle, event.x, event.y, width, height)
                            ?: onGizmoDragStart?.invoke()
                    }
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (cutMode && sculptActive) {
                    onSculptStroke?.invoke(Float.NaN, Float.NaN, 0f, 0f, width, height, false, 1f)
                }
                if (sculptActive && !firstSculptEvent) {
                    onSculptEnd?.invoke()
                }
                if (activeGizmoHandle != GizmoHandle.NONE) {
                    onGizmoDragEnd?.invoke()
                    activeGizmoHandle = GizmoHandle.NONE
                    snap?.let { renderer.snapshot = it.copy(activeGizmoHandle = GizmoHandle.NONE) }
                }
                isMultiTouch = true
                sculptActive = false
                onBrushCursorChanged?.invoke(0f, 0f, false)
                if (event.pointerCount >= 2) {
                    lastTwoFingerMidX = (event.getX(0) + event.getX(1)) * 0.5f
                    lastTwoFingerMidY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    isMultiTouch = true
                    val midX = (event.getX(0) + event.getX(1)) * 0.5f
                    val midY = (event.getY(0) + event.getY(1)) * 0.5f
                    val pdx = midX - lastTwoFingerMidX
                    val pdy = midY - lastTwoFingerMidY
                    lastTwoFingerMidX = midX; lastTwoFingerMidY = midY
                    onPan?.invoke(pdx, pdy)
                    requestRender()
                    return true
                }
                if (isMultiTouch) return true

                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x; lastY = event.y
                if (hypot(event.x - downX, event.y - downY) > 6f) {
                    isDragging = true
                }

                when {
                    sculptActive && isDragging -> {
                        val pressure = readPressure(event)
                        if (firstSculptEvent) { smoothX = event.x; smoothY = event.y }
                        else { smoothX += (event.x - smoothX) * 0.6f; smoothY += (event.y - smoothY) * 0.6f }
                        onBrushCursorChanged?.invoke(smoothX, smoothY, true)
                        onSculptStroke?.invoke(smoothX, smoothY, dx, dy, width, height, firstSculptEvent, pressure)
                        firstSculptEvent = false
                        requestRender()
                    }
                    activeGizmoHandle != GizmoHandle.NONE -> {
                        // Strictly locked to grabbed gizmo handle — NEVER falls through to camera orbit!
                        val handleCb = onGizmoHandleDrag
                        if (handleCb != null) {
                            handleCb(activeGizmoHandle, event.x, event.y, dx, dy, width, height)
                        } else {
                            onGizmoDrag?.invoke(activeGizmoHandle.axis, dx, dy, width, height)
                        }
                        requestRender()
                    }
                    isDragging -> {
                        if (panMode) {
                            onPan?.invoke(dx, dy)
                        } else {
                            onOrbit?.invoke(dx, dy)
                        }
                        requestRender()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                onBrushCursorChanged?.invoke(0f, 0f, false)
                if (cutMode && event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    onSculptStroke?.invoke(Float.NaN, Float.NaN, 0f, 0f, width, height, false, 1f)
                }
                if (sculptActive && isDragging && !firstSculptEvent) {
                    onSculptEnd?.invoke()
                }
                if (activeGizmoHandle != GizmoHandle.NONE) {
                    onGizmoDragEnd?.invoke()
                    activeGizmoHandle = GizmoHandle.NONE
                    snap?.let { renderer.snapshot = it.copy(activeGizmoHandle = GizmoHandle.NONE) }
                    requestRender()
                } else if (!isDragging && !isMultiTouch && event.actionMasked == MotionEvent.ACTION_UP) {
                    if (snap?.isSculptMode == true && sculptActive) {
                        val pressure = readPressure(event)
                        onSculptStroke?.invoke(event.x, event.y, 0f, 0f, width, height, true, pressure)
                        onSculptEnd?.invoke()
                    } else if (snap?.isSculptMode != true) {
                        onTap?.invoke(event.x, event.y, width, height)
                    }
                    requestRender()
                }
                isDragging = false
                isMultiTouch = false
                sculptActive = false
            }
        }
        return true
    }

    private fun hitTestGizmoHandle(sx: Float, sy: Float, snap: ViewportRenderSnapshot): GizmoHandle {
        val obj = snap.scene.activeObject ?: return GizmoHandle.NONE
        if (!obj.visible || !snap.scene.isCollectionVisible(obj.collectionId)) return GizmoHandle.NONE
        val opt = snap.settings.gizmoOptions
        val showMove = opt.showMove || snap.tool == TransformTool.MOVE || snap.tool == TransformTool.TRANSFORM
        val showRotate = opt.showRotate || snap.tool == TransformTool.ROTATE || snap.tool == TransformTool.TRANSFORM
        val showScale = opt.showScale || snap.tool == TransformTool.SCALE || snap.tool == TransformTool.TRANSFORM
        if (!showMove && !showRotate && !showScale) return GizmoHandle.NONE

        val center = ViewportGLRenderer.computeGizmoCenter(obj, obj.transform, snap.editMode, snap.settings.transformPivot, snap.cursor3D)
        val scale = GizmoMath.computeGizmoScale(snap.camera.eyePosition.distanceTo(center))
        val selNormal = obj.mesh?.selectedFaces?.firstOrNull()?.let { obj.mesh.faces.getOrNull(it)?.normal(obj.mesh.vertices) }
        val basis = GizmoMath.computeBasis(snap.settings.transformOrientation, obj.transform.toRotationMatrix(), selNormal)

        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val arrowThresh = (28f * density).coerceIn(28f, 76f)
        val ringThresh = (24f * density).coerceIn(24f, 64f)

        return GizmoMath.hitTestHandle(
            sx = sx,
            sy = sy,
            center = center,
            scale = scale,
            basis = basis,
            showMove = showMove,
            showRotate = showRotate,
            showScale = showScale,
            arrowThresholdPx = arrowThresh,
            ringThresholdPx = ringThresh,
            project = { pt -> snap.camera.projectToScreen(pt, width.coerceAtLeast(1), height.coerceAtLeast(1)) }
        )
    }
}

@Composable
fun Viewport3DSurface(
    snapshot: ViewportRenderSnapshot,
    modifier: Modifier = Modifier,
    onViewReady: ((InteractiveViewportGLView) -> Unit)? = null,
    cutMode: Boolean = false,
    panMode: Boolean = false,
    onOrbit: (Float, Float) -> Unit,
    onPan: (Float, Float) -> Unit,
    onZoom: (Float) -> Unit,
    onTap: (Float, Float, Int, Int) -> Unit,
    onGizmoDragStart: () -> Unit = {},
    onGizmoDrag: (TransformAxis, Float, Float, Int, Int) -> Unit = { _, _, _, _, _ -> },
    onGizmoDragEnd: () -> Unit = {},
    onGizmoHandleDragStart: ((GizmoHandle, Float, Float, Int, Int) -> Unit)? = null,
    onGizmoHandleDrag: ((GizmoHandle, Float, Float, Float, Float, Int, Int) -> Unit)? = null,
    onSculptStroke: (Float, Float, Float, Float, Int, Int, Boolean, Float) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSculptEnd: () -> Unit = {},
    onBrushCursorChanged: (Float, Float, Boolean) -> Unit = { _, _, _ -> }
) {
    var viewRef by remember { mutableStateOf<InteractiveViewportGLView?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            InteractiveViewportGLView(ctx).apply {
                this.cutMode = cutMode
                this.panMode = panMode
                renderer.snapshot = snapshot
                this.onOrbit = onOrbit
                this.onPan = onPan
                this.onZoom = onZoom
                this.onTap = onTap
                this.onGizmoDragStart = onGizmoDragStart
                this.onGizmoDrag = onGizmoDrag
                this.onGizmoDragEnd = onGizmoDragEnd
                this.onGizmoHandleDragStart = onGizmoHandleDragStart
                this.onGizmoHandleDrag = onGizmoHandleDrag
                this.onSculptStroke = onSculptStroke
                this.onSculptEnd = onSculptEnd
                this.onBrushCursorChanged = onBrushCursorChanged
                onResume()
                requestRender()
                viewRef = this
                onViewReady?.invoke(this)
            }
        },
        update = { view ->
            view.cutMode = cutMode
            view.panMode = panMode
            // Keep live active gizmo handle highlight intact while dragging
            val currentActive = view.renderer.snapshot?.activeGizmoHandle ?: GizmoHandle.NONE
            view.renderer.snapshot = if (currentActive != GizmoHandle.NONE) {
                snapshot.copy(activeGizmoHandle = currentActive)
            } else snapshot
            view.onOrbit = onOrbit
            view.onPan = onPan
            view.onZoom = onZoom
            view.onTap = onTap
            view.onGizmoDragStart = onGizmoDragStart
            view.onGizmoDrag = onGizmoDrag
            view.onGizmoDragEnd = onGizmoDragEnd
            view.onGizmoHandleDragStart = onGizmoHandleDragStart
            view.onGizmoHandleDrag = onGizmoHandleDrag
            view.onSculptStroke = onSculptStroke
            view.onSculptEnd = onSculptEnd
            view.onBrushCursorChanged = onBrushCursorChanged
            view.requestRender()
        }
    )

    LaunchedEffect(snapshot) {
        viewRef?.requestRender()
    }

    DisposableEffect(Unit) {
        viewRef?.onResume()
        onDispose {
            viewRef?.onPause()
        }
    }
}
