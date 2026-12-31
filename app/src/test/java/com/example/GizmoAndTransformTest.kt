package com.example

import com.example.core.GizmoHandle
import com.example.core.GizmoMath
import com.example.core.Mat4
import com.example.core.Quat
import com.example.core.Transform
import com.example.core.TransformOrientation
import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import com.example.modeling.ModelingOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GizmoAndTransformTest {

    private fun makeOffCenterCube(size: Float = 1.6f): EditableMesh {
        val h = size * 0.5f
        val verts = listOf(
            Vec3(-h, 0f, -h),
            Vec3(h, 0f, -h),
            Vec3(h, 0f, h),
            Vec3(-h, 0f, h),
            Vec3(-h, size, -h),
            Vec3(h, size, -h),
            Vec3(h, size, h),
            Vec3(-h, size, h)
        )
        val faces = listOf(
            MeshFace(listOf(0, 1, 2, 3)), // bottom (-Y)
            MeshFace(listOf(4, 7, 6, 5)), // top (+Y)
            MeshFace(listOf(0, 4, 5, 1)), // back (-Z)
            MeshFace(listOf(2, 6, 7, 3)), // front (+Z)
            MeshFace(listOf(0, 3, 7, 4)), // left (-X)
            MeshFace(listOf(1, 5, 6, 2))  // right (+X)
        )
        return EditableMesh(vertices = verts, faces = faces, selectedFaces = setOf(1))
    }

    private fun makeProjector(
        eye: Vec3,
        target: Vec3,
        width: Float = 1000f,
        height: Float = 1000f,
        fovYDeg: Float = 45f
    ): (Vec3) -> Vec2? {
        val view = Mat4.lookAt(eye, target, Vec3.UP)
        val proj = Mat4.perspective(fovYDeg, width / height, 0.1f, 100f)
        val vp = proj * view
        return { p ->
            val m = vp.data
            val x = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
            val y = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
            val w = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]
            if (w <= 1e-4f) null
            else Vec2(
                x = (x / w * 0.5f + 0.5f) * width,
                y = (1f - (y / w * 0.5f + 0.5f)) * height
            )
        }
    }

    private fun assertVec3Near(expected: Vec3, actual: Vec3, eps: Float = 1e-3f) {
        assertEquals("x mismatch", expected.x, actual.x, eps)
        assertEquals("y mismatch", expected.y, actual.y, eps)
        assertEquals("z mismatch", expected.z, actual.z, eps)
    }

    @Test
    fun quaternionEulerRoundTripPreservesOrientation() {
        val samples = listOf(
            Vec3(0f, 0f, 0f),
            Vec3(35f, -50f, 20f),
            Vec3(-40f, 120f, -15f),
            Vec3(12f, 88f, 64f)
        )
        val testVec = Vec3(0.4f, -0.7f, 0.5f).normalized()
        for (euler in samples) {
            val q = Quat.fromEulerDeg(euler.x, euler.y, euler.z)
            val matFromEuler = Mat4.fromEulerDeg(euler.x, euler.y, euler.z)
            val matFromQuat = q.toMat4()
            assertVec3Near(
                matFromEuler.transformVector(testVec),
                matFromQuat.transformVector(testVec),
                eps = 1e-4f
            )
            val backEuler = q.toEulerDeg()
            val matRoundTrip = Mat4.fromEulerDeg(backEuler.x, backEuler.y, backEuler.z)
            assertVec3Near(
                matFromEuler.transformVector(testVec),
                matRoundTrip.transformVector(testVec),
                eps = 1e-3f
            )
        }
    }

    @Test
    fun rotateAroundWorldPointKeepsOffCenterCubeAnchored() {
        val localCenter = Vec3(0f, 0.8f, 0f)
        var t = Transform(position = Vec3(1.5f, 0.0f, -0.75f))
        val initialWorldPivot = t.toMatrix().transformPoint(localCenter)

        val steps = listOf(
            Vec3.RIGHT to 42f,
            Vec3.UP to -73f,
            Vec3.FORWARD to 29f,
            Vec3(1f, 1f, 0.5f).normalized() to 115f
        )
        for ((axis, angle) in steps) {
            t = t.rotatedAroundWorldPoint(initialWorldPivot, axis, angle)
            val actualWorldPivot = t.toMatrix().transformPoint(localCenter)
            assertVec3Near(initialWorldPivot, actualWorldPivot, eps = 1e-3f)
        }
    }

    @Test
    fun scaleAroundWorldPointKeepsPivotStationary() {
        val localCenter = Vec3(0f, 0.8f, 0f)
        val t = Transform(position = Vec3(-1f, 0.2f, 2f), rotationDeg = Vec3(15f, 35f, -10f))
        val worldPivot = t.toMatrix().transformPoint(localCenter)
        val scaled = t.scaledAroundWorldPoint(worldPivot, Vec3(1.8f, 0.6f, 2.2f))
        val afterPivot = scaled.toMatrix().transformPoint(localCenter)
        assertVec3Near(worldPivot, afterPivot, eps = 1e-3f)
    }

    @Test
    fun computeBasisReflectsLocalOrientation() {
        val rot = Mat4.rotateY(90f)
        val (lx, ly, lz) = GizmoMath.computeBasis(TransformOrientation.LOCAL, rot)
        assertVec3Near(Vec3(0f, 0f, -1f), lx, eps = 1e-4f)
        assertVec3Near(Vec3(0f, 1f, 0f), ly, eps = 1e-4f)
        assertVec3Near(Vec3(1f, 0f, 0f), lz, eps = 1e-4f)

        val (gx, gy, gz) = GizmoMath.computeBasis(TransformOrientation.GLOBAL, rot)
        assertVec3Near(Vec3.RIGHT, gx)
        assertVec3Near(Vec3.UP, gy)
        assertVec3Near(Vec3.FORWARD, gz)

        val m = GizmoMath.basisToMatrix(lx, ly, lz)
        assertVec3Near(lx, m.transformVector(Vec3.RIGHT))
        assertVec3Near(ly, m.transformVector(Vec3.UP))
        assertVec3Near(lz, m.transformVector(Vec3.FORWARD))
    }

    @Test
    fun hitTestHandlePicksRotateRingAndMoveShaftAndScaleTip() {
        val eye = Vec3(0f, 0f, 6f)
        val center = Vec3.ZERO
        val project = makeProjector(eye, center)
        val scale = 1.0f
        val basis = GizmoMath.computeBasis(TransformOrientation.GLOBAL, Mat4.identity())

        // Rotate mode: pick a non-intersection point (45 deg) exclusively on the Z ring (XY plane)
        val diag = GizmoMath.RING_RADIUS * scale * 0.70710677f
        val zRingPoint = project(Vec3(diag, diag, 0f))!!
        val rotHit = GizmoMath.hitTestHandle(
            sx = zRingPoint.x,
            sy = zRingPoint.y,
            center = center,
            scale = scale,
            basis = basis,
            showMove = false,
            showRotate = true,
            showScale = false,
            arrowThresholdPx = 28f,
            ringThresholdPx = 24f,
            project = project
        )
        assertEquals(GizmoHandle.ROTATE_Z, rotHit)

        // Combined mode: tip box picks SCALE_X, shaft midpoint picks MOVE_X, far corner picks NONE
        val tipPx = project(Vec3(GizmoMath.SCALE_BOX_OFFSET * scale, 0f, 0f))!!
        assertEquals(
            GizmoHandle.SCALE_X,
            GizmoMath.hitTestHandle(
                sx = tipPx.x,
                sy = tipPx.y,
                center = center,
                scale = scale,
                basis = basis,
                showMove = true,
                showRotate = true,
                showScale = true,
                arrowThresholdPx = 28f,
                ringThresholdPx = 24f,
                project = project
            )
        )

        val shaftPx = project(Vec3(0.5f * scale, 0f, 0f))!!
        assertEquals(
            GizmoHandle.MOVE_X,
            GizmoMath.hitTestHandle(
                sx = shaftPx.x,
                sy = shaftPx.y,
                center = center,
                scale = scale,
                basis = basis,
                showMove = true,
                showRotate = true,
                showScale = true,
                arrowThresholdPx = 28f,
                ringThresholdPx = 24f,
                project = project
            )
        )

        assertEquals(
            GizmoHandle.NONE,
            GizmoMath.hitTestHandle(
                sx = 20f,
                sy = 20f,
                center = center,
                scale = scale,
                basis = basis,
                showMove = true,
                showRotate = true,
                showScale = true,
                arrowThresholdPx = 28f,
                ringThresholdPx = 24f,
                project = project
            )
        )
    }

    @Test
    fun screenRotationReversesSignOnOppositeSidesOfRing() {
        val eye = Vec3(0f, 0f, 6f)
        val pivot = Vec3.ZERO
        val project = makeProjector(eye, pivot)
        val pivotScreen = project(pivot)!!
        val top = project(Vec3(0f, 1f, 0f))!!
        val bottom = project(Vec3(0f, -1f, 0f))!!

        val deltaTop = GizmoMath.computeScreenRotationDeg(
            touchX = top.x,
            touchY = top.y,
            dx = 20f,
            dy = 0f,
            pivotScreen = pivotScreen,
            axisWorld = Vec3.FORWARD,
            eyePos = eye,
            pivotWorld = pivot,
            project = project
        )
        val deltaBottom = GizmoMath.computeScreenRotationDeg(
            touchX = bottom.x,
            touchY = bottom.y,
            dx = 20f,
            dy = 0f,
            pivotScreen = pivotScreen,
            axisWorld = Vec3.FORWARD,
            eyePos = eye,
            pivotWorld = pivot,
            project = project
        )
        assertTrue("Expected opposite rotation signs, got top=$deltaTop bottom=$deltaBottom", deltaTop * deltaBottom < 0f)
        assertTrue(abs(abs(deltaTop) - abs(deltaBottom)) < 1e-3f)
    }

    @Test
    fun modelingOpsSupportDepthSegmentsAndMultipleCuts() {
        val cube = makeOffCenterCube()

        // Inset with positive depth lifts inner face along its +Y normal
        val insetFlat = ModelingOps.insetSelectedFaces(cube, factor = 0.3f, depth = 0f)
        val insetRaised = ModelingOps.insetSelectedFaces(cube, factor = 0.3f, depth = 0.25f)
        assertEquals(cube.faces.size + 4, insetRaised.faces.size)
        val flatCenter = insetFlat.faces[1].center(insetFlat.vertices)
        val raisedCenter = insetRaised.faces[1].center(insetRaised.vertices)
        assertTrue("Raised inset should move along face normal", raisedCenter.y > flatCenter.y + 0.1f)

        // Multi-segment bevel adds more rings than 1-segment bevel
        val bevel1 = ModelingOps.bevelMesh(cube, amount = 0.24f, segments = 1)
        val bevel3 = ModelingOps.bevelMesh(cube, amount = 0.24f, segments = 3)
        assertTrue("3-segment bevel should create more faces", bevel3.faces.size > bevel1.faces.size)

        // Loop cut with 3 cuts adds more faces than 1 cut
        val cut1 = ModelingOps.loopCut(cube, axisIndex = 1, cuts = 1)
        val cut3 = ModelingOps.loopCut(cube, axisIndex = 1, cuts = 3)
        assertEquals(10, cut1.faces.size)
        assertEquals(18, cut3.faces.size)
    }
}
