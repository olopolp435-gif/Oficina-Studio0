package com.example

import com.example.animation.RobloxRig
import com.example.core.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test

class RobloxRigTest {
    @Test
    fun restPoseIsTheIdentityForEveryJoint() {
        val identity = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        for (part in RobloxRig.parts) {
            val result = RobloxRig.jointCFrame(part.basis, Vec3.ZERO, Vec3.ZERO)
            for (i in identity.indices) assertEquals(identity[i], result[i], 0.001f)
        }
    }
}
