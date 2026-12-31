package com.example.animation

import com.example.core.Mat4
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import java.util.Locale

/** R6 dummy (1 stud = 0.4 units, facing +Z) and export of its animation as a Roblox KeyframeSequence. */
object RobloxRig {
    private const val STUD = 0.4f

    /** Rows of the R6 Motor6D joint rotation. */
    private val CENTER = floatArrayOf(-1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f)
    private val RIGHT = floatArrayOf(0f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 0f)
    private val LEFT = floatArrayOf(0f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 0f)

    /** [joint] is where the part rotates; [min] and [max] are its box around the joint, in studs. */
    class Part(val name: String, val joint: Vec3, val min: Vec3, val max: Vec3, val basis: FloatArray)

    val parts = listOf(
        Part("Torso", Vec3(0f, 3f, 0f), Vec3(-1f, -1f, -0.5f), Vec3(1f, 1f, 0.5f), CENTER),
        Part("Head", Vec3(0f, 4f, 0f), Vec3(-0.6f, 0f, -0.6f), Vec3(0.6f, 1.2f, 0.6f), CENTER),
        Part("Right Arm", Vec3(-1f, 3.5f, 0f), Vec3(-1f, -1.5f, -0.5f), Vec3(0f, 0.5f, 0.5f), RIGHT),
        Part("Left Arm", Vec3(1f, 3.5f, 0f), Vec3(0f, -1.5f, -0.5f), Vec3(1f, 0.5f, 0.5f), LEFT),
        Part("Right Leg", Vec3(-1f, 2f, 0f), Vec3(0f, -2f, -0.5f), Vec3(1f, 0f, 0.5f), RIGHT),
        Part("Left Leg", Vec3(1f, 2f, 0f), Vec3(-1f, -2f, -0.5f), Vec3(0f, 0f, 0.5f), LEFT)
    )

    fun objectName(part: Part) = "R6 ${part.name}"

    fun createObjects(materialId: String): List<SceneObject> = parts.map { part ->
        val a = part.min * STUD
        val b = part.max * STUD
        val verts = listOf(
            Vec3(a.x, a.y, b.z), Vec3(b.x, a.y, b.z), Vec3(b.x, b.y, b.z), Vec3(a.x, b.y, b.z),
            Vec3(a.x, a.y, a.z), Vec3(b.x, a.y, a.z), Vec3(b.x, b.y, a.z), Vec3(a.x, b.y, a.z)
        )
        val faces = listOf(
            listOf(0, 1, 2, 3), listOf(5, 4, 7, 6), listOf(4, 0, 3, 7),
            listOf(1, 5, 6, 2), listOf(3, 2, 6, 7), listOf(4, 5, 1, 0)
        ).map { MeshFace(it) }
        SceneObject(
            name = objectName(part),
            type = SceneObjectType.MESH,
            transform = com.example.core.Transform(position = part.joint * STUD),
            mesh = EditableMesh(vertices = verts, faces = faces),
            materialId = materialId
        )
    }

    fun exportKeyframeSequence(scene: SceneState): String {
        val rig = parts.map { part ->
            part to (scene.objects.firstOrNull { it.name == objectName(part) }
                ?: error("Adicione o boneco R6 na tela de animação antes de exportar."))
        }
        val anim = scene.animation
        val last = rig.flatMap { anim.tracks[it.second.id]?.keyframes.orEmpty() }.maxOfOrNull { it.frame }
            ?: error("Grave pelo menos uma pose antes de exportar.")

        val xml = StringBuilder("<roblox version=\"4\">\n<Item class=\"KeyframeSequence\"><Properties>")
        xml.append("<string name=\"Name\">Forge3D</string><bool name=\"Loop\">${anim.loop}</bool>")
        xml.append("<token name=\"Priority\">2</token></Properties>\n")
        // One keyframe per frame keeps the easing exactly as previewed in the app.
        for (frame in 0..last) {
            xml.append("<Item class=\"Keyframe\"><Properties><string name=\"Name\">Keyframe</string>")
            xml.append("<float name=\"Time\">${num(frame.toFloat() / anim.fps.coerceAtLeast(1))}</float></Properties>\n")
            openPose(xml, "HumanoidRootPart", identityCFrame())
            rig.forEachIndexed { index, (part, obj) ->
                val rest = part.joint * STUD
                val f = frame.toFloat()
                val position = anim.evaluateVec3(obj.id, KeyframeProperty.POSITION, f, obj.transform.position)
                val rotation = anim.evaluateVec3(obj.id, KeyframeProperty.ROTATION, f, obj.transform.rotationDeg)
                openPose(xml, part.name, jointCFrame(part.basis, rotation, (position - rest) * (1f / STUD)))
                if (index != 0) xml.append("</Item>\n") // limbs and head stay inside the Torso pose
            }
            xml.append("</Item>\n</Item>\n</Item>\n")
        }
        return xml.append("</Item>\n</roblox>\n").toString()
    }

    /** x, y, z followed by the 3x3 rotation rows, in the joint's own space. */
    fun jointCFrame(basis: FloatArray, rotationDeg: Vec3, offsetStuds: Vec3): FloatArray {
        val m = Mat4.fromEulerDeg(rotationDeg.x, rotationDeg.y, rotationDeg.z)
        val columns = listOf(
            m.transformVector(Vec3(1f, 0f, 0f)),
            m.transformVector(Vec3(0f, 1f, 0f)),
            m.transformVector(Vec3(0f, 0f, 1f))
        ).map { floatArrayOf(it.x, it.y, it.z) }
        // Roblox characters face -Z, so turn everything 180 degrees around Y.
        val flip = floatArrayOf(-1f, 1f, -1f)
        val world = FloatArray(9) { columns[it % 3][it / 3] * flip[it / 3] * flip[it % 3] }
        val offset = floatArrayOf(-offsetStuds.x, offsetStuds.y, -offsetStuds.z)
        val result = FloatArray(12)
        for (i in 0 until 3) {
            for (k in 0 until 3) result[i] += basis[k * 3 + i] * offset[k]
            for (j in 0 until 3) {
                for (k in 0 until 3) for (l in 0 until 3) {
                    result[3 + i * 3 + j] += basis[k * 3 + i] * world[k * 3 + l] * basis[l * 3 + j]
                }
            }
        }
        return result
    }

    private fun identityCFrame() = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    private fun num(value: Float) = String.format(Locale.US, "%.6f", value)

    private fun openPose(xml: StringBuilder, name: String, cframe: FloatArray) {
        val tags = listOf("X", "Y", "Z", "R00", "R01", "R02", "R10", "R11", "R12", "R20", "R21", "R22")
        xml.append("<Item class=\"Pose\"><Properties><string name=\"Name\">$name</string>")
        xml.append("<float name=\"Weight\">1</float><CoordinateFrame name=\"CFrame\">")
        tags.forEachIndexed { i, tag -> xml.append("<$tag>${num(cframe[i])}</$tag>") }
        xml.append("</CoordinateFrame></Properties>\n")
    }
}
