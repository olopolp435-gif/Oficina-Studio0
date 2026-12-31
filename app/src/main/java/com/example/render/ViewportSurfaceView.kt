package com.example.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.GeometryMath
import com.example.core.TransformAxis
import com.example.core.TransformTool
import com.example.core.Vec3
import kotlin.math.hypot

/**
 * Interactive OpenGL ES 2.0 GLSurfaceView with reliable lifecycle (onResume/onPause),
 * 1-finger orbit, 1-finger projected axis gizmo Move/Rotate/Scale, 1-finger sculpting,
 * 2-finger pinch zoom & pan, and forgiving tap raycast selection.
 */
class InteractiveViewportGLView(context: Context) : GLSurfaceView(context) {
    val renderer = ViewportGLRenderer(context)

    /** While true, a one-finger drag draws a cut line, even when it starts outside the mesh. */
    var cutMode = false
    var onOrbit: ((dx: Float, dy: Float) -> Unit)? = null
    var onPan: ((dx: Float, dy: Float) -> Unit)? = null
    var onZoom: ((scaleFactor: Float) -> Unit)? = null
    var onTap: ((x: Float, y: Float, w: Int, h: Int) -> Unit)? = null
    var onGizmoDrag: ((axis: TransformAxis, dx: Float, dy: Float, w: Int, h: Int) -> Unit)? = null
    var onGizmoDragStart: (() -> Unit)? = null
    var onGizmoDragEnd: (() -> Unit)? = null
    var onSculptStroke: ((x: Float, y: Float, dx: Float, dy: Float, w: Int, h: Int, isFirst: Boolean, pressure: Float) -> Unit)? = null
    var onSculptEnd: (() -> Unit)? = null
    var onBrushCursorChanged: ((x: Float, y: Float, active: Boolean) -> Unit)? = null

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false
    private var isMultiTouch = false
    private var activeGizmoAxis = TransformAxis.NONE
    private var sculptActive = false
    private var firstSculptEvent = false
    private var lastTwoFingerMidX = 0f
    private var lastTwoFingerMidY = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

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
                for (samples in intArrayOf(4, 2, 0)) {
                    val attrs = intArrayOf(
                        javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, 16,
                        javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
                        javax.microedition.khronos.egl.EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0,
                        javax.microedition.khronos.egl.EGL10.EGL_SAMPLES, samples,
                        javax.microedition.khronos.egl.EGL10.EGL_NONE
                    )
                    val configs = arrayOfNulls<javax.microedition.khronos.egl.EGLConfig>(1)
                    val count = IntArray(1)
                    if (egl.eglChooseConfig(display, attrs, configs, 1, count) && count[0] > 0) return configs[0]!!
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
                activeGizmoAxis = TransformAxis.NONE

                if (snap?.isSculptMode == true) {
                    if (cutMode || hitsActiveMesh(event.x, event.y, snap)) {
                        sculptActive = true
                        firstSculptEvent = true
                        onBrushCursorChanged?.invoke(event.x, event.y, true)
                    } else {
                        // Touching background orbits camera cleanly with 1 finger
                        onBrushCursorChanged?.invoke(event.x, event.y, false)
                    }
                } else if (snap != null && snap.tool != TransformTool.SELECT && snap.scene.activeObject != null) {
                    activeGizmoAxis = hitTestGizmoAxis(event.x, event.y, snap)
                    if (activeGizmoAxis != TransformAxis.NONE) {
                        onGizmoDragStart?.invoke()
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
                isMultiTouch = true
                activeGizmoAxis = TransformAxis.NONE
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
                if (hypot(event.x - downX, event.y - downY) > touchSlop) {
                    isDragging = true
                }

                when {
                    sculptActive && isDragging -> {
                        val pressure = readPressure(event)
                        onBrushCursorChanged?.invoke(event.x, event.y, true)
                        onSculptStroke?.invoke(event.x, event.y, dx, dy, width, height, firstSculptEvent, pressure)
                        firstSculptEvent = false
                        requestRender()
                    }
                    activeGizmoAxis != TransformAxis.NONE -> {
                        onGizmoDrag?.invoke(activeGizmoAxis, dx, dy, width, height)
                        requestRender()
                    }
                    isDragging -> {
                        onOrbit?.invoke(dx, dy)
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
                if (activeGizmoAxis != TransformAxis.NONE) {
                    onGizmoDragEnd?.invoke()
                    activeGizmoAxis = TransformAxis.NONE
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

    private fun hitTestGizmoAxis(sx: Float, sy: Float, snap: ViewportRenderSnapshot): TransformAxis {
        val obj = snap.scene.activeObject ?: return TransformAxis.NONE
        val center = if (obj.mesh != null) {
            obj.transform.toMatrix().transformPoint(obj.mesh.computeCenter())
        } else obj.transform.position
        val scale = (snap.camera.eyePosition.distanceTo(center) * 0.23f).coerceIn(0.45f, 3.5f)

        // Test the actual projected rotation rings, not a circular approximation based on
        // one projected axis. This prevents a missed ring drag from falling through to orbit.
        if (snap.tool == TransformTool.ROTATE) {
            var bestAxis = TransformAxis.NONE
            var bestDist = 48f
            val segments = 64
            for (axis in listOf(TransformAxis.X, TransformAxis.Y, TransformAxis.Z)) {
                var previous: Pair<Float, Float>? = null
                for (i in 0..segments) {
                    val angle = (i % segments) * (2.0 * Math.PI / segments)
                    val c = kotlin.math.cos(angle).toFloat() * scale
                    val sn = kotlin.math.sin(angle).toFloat() * scale
                    val offset = when (axis) {
                        TransformAxis.X -> Vec3(0f, c, sn)
                        TransformAxis.Y -> Vec3(c, 0f, sn)
                        else -> Vec3(c, sn, 0f)
                    }
                    val projected = snap.camera.projectToScreen(center + offset, width, height) ?: continue
                    val current = projected.x to projected.y
                    val prev = previous
                    if (prev != null) {
                        val distance = GeometryMath.pointToSegmentDistance2D(
                            sx, sy, prev.first, prev.second, current.first, current.second
                        )
                        if (distance < bestDist) {
                            bestDist = distance
                            bestAxis = axis
                        }
                    }
                    previous = current
                }
            }
            return bestAxis
        }

        val pO = snap.camera.projectToScreen(center, width, height) ?: return TransformAxis.NONE
        val axes = listOf(
            TransformAxis.X to Vec3(scale * 1.2f, 0f, 0f),
            TransformAxis.Y to Vec3(0f, scale * 1.2f, 0f),
            TransformAxis.Z to Vec3(0f, 0f, scale * 1.2f)
        )
        var bestAxis = TransformAxis.NONE
        var bestDist = 52f
        for ((axis, offset) in axes) {
            val endPt = snap.camera.projectToScreen(center + offset, width, height) ?: continue
            val d = GeometryMath.pointToSegmentDistance2D(sx, sy, pO.x, pO.y, endPt.x, endPt.y)
            if (d < bestDist) {
                bestDist = d
                bestAxis = axis
            }
        }
        return bestAxis
    }
}

@Composable
fun Viewport3DSurface(
    snapshot: ViewportRenderSnapshot,
    modifier: Modifier = Modifier,
    onViewReady: ((InteractiveViewportGLView) -> Unit)? = null,
    cutMode: Boolean = false,
    onOrbit: (Float, Float) -> Unit,
    onPan: (Float, Float) -> Unit,
    onZoom: (Float) -> Unit,
    onTap: (Float, Float, Int, Int) -> Unit,
    onGizmoDragStart: () -> Unit = {},
    onGizmoDrag: (TransformAxis, Float, Float, Int, Int) -> Unit = { _, _, _, _, _ -> },
    onGizmoDragEnd: () -> Unit = {},
    onSculptStroke: (Float, Float, Float, Float, Int, Int, Boolean, Float) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSculptEnd: () -> Unit = {},
    onBrushCursorChanged: (Float, Float, Boolean) -> Unit = { _, _, _ -> }
) {
    var viewRef by remember { mutableStateOf<InteractiveViewportGLView?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            InteractiveViewportGLView(ctx).apply {
                renderer.snapshot = snapshot
                this.onOrbit = onOrbit
                this.onPan = onPan
                this.onZoom = onZoom
                this.onTap = onTap
                this.onGizmoDragStart = onGizmoDragStart
                this.onGizmoDrag = onGizmoDrag
                this.onGizmoDragEnd = onGizmoDragEnd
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
            view.renderer.snapshot = snapshot
            view.onOrbit = onOrbit
            view.onPan = onPan
            view.onZoom = onZoom
            view.onTap = onTap
            view.onGizmoDragStart = onGizmoDragStart
            view.onGizmoDrag = onGizmoDrag
            view.onGizmoDragEnd = onGizmoDragEnd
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
