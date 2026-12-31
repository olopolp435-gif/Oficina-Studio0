package com.example.projects

import com.example.animation.AnimationState
import com.example.animation.InterpolationType
import com.example.animation.Keyframe
import com.example.animation.KeyframeProperty
import com.example.animation.ObjectAnimationTrack
import com.example.core.Transform
import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import com.example.materials.MaterialData
import com.example.modeling.MeshModifier
import com.example.modeling.ModifierType
import com.example.materials.ProceduralTextureType
import com.example.scene.CameraData
import com.example.scene.LightData
import com.example.scene.LightType
import com.example.scene.SceneCollection
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import org.json.JSONArray
import org.json.JSONObject

/**
 * Documented Forge3D native project format (.f3d) — UTF-8 JSON schema v1.
 * Explicitly distinct from Blender's .blend format.
 */
object F3DSerializer {
    const val FORMAT_VERSION = 1
    const val FILE_EXTENSION = "f3d"

    fun encode(scene: SceneState): String {
        val root = JSONObject()
        root.put("format", "Forge3D_Project")
        root.put("version", FORMAT_VERSION)
        root.put("projectId", scene.projectId)
        root.put("projectName", scene.projectName)
        root.put("lastModifiedMs", System.currentTimeMillis())
        root.put("activeObjectId", scene.activeObjectId ?: JSONObject.NULL)
        root.put("activeCameraObjectId", scene.activeCameraObjectId ?: JSONObject.NULL)

        // Collections
        val colArr = JSONArray()
        for (c in scene.collections) {
            colArr.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("visible", c.visible)
                put("expanded", c.expanded)
            })
        }
        root.put("collections", colArr)

        // Materials
        val matArr = JSONArray()
        for (m in scene.materials) {
            matArr.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("colorArgb", m.colorArgb)
                put("roughness", m.roughness.toDouble())
                put("metallic", m.metallic.toDouble())
                put("opacity", m.opacity.toDouble())
                put("emissiveStrength", m.emissiveStrength.toDouble())
                put("textureType", m.textureType.name)
                put("customTextureUri", m.customTextureUri ?: JSONObject.NULL)
                put("uvScale", vec2Json(m.uvScale))
                put("uvOffset", vec2Json(m.uvOffset))
            })
        }
        root.put("materials", matArr)

        // Objects
        val objArr = JSONArray()
        for (o in scene.objects) {
            val jo = JSONObject()
            jo.put("id", o.id)
            jo.put("name", o.name)
            jo.put("type", o.type.name)
            jo.put("collectionId", o.collectionId)
            jo.put("visible", o.visible)
            jo.put("locked", o.locked)
            jo.put("materialId", o.materialId)
            jo.put("position", vec3Json(o.transform.position))
            jo.put("rotationDeg", vec3Json(o.transform.rotationDeg))
            jo.put("scale", vec3Json(o.transform.scale))
            jo.put("pivot", vec3Json(o.transform.pivot))

            o.mesh?.let { mesh ->
                val jm = JSONObject()
                jm.put("smoothShading", mesh.smoothShading)
                val vArr = JSONArray()
                for (v in mesh.vertices) {
                    vArr.put(v.x.toDouble()); vArr.put(v.y.toDouble()); vArr.put(v.z.toDouble())
                }
                jm.put("vertices", vArr)
                val fArr = JSONArray()
                for (f in mesh.faces) {
                    val jf = JSONArray()
                    for (idx in f.vertexIndices) jf.put(idx)
                    fArr.put(jf)
                }
                jm.put("faces", fArr)
                jo.put("mesh", jm)
            }

            // Modifier stack is serialized independently from the source mesh.
            val modifierArr = JSONArray()
            o.modifiers.forEach { modifier ->
                modifierArr.put(JSONObject().apply {
                    put("id", modifier.id)
                    put("type", modifier.type.name)
                    put("enabled", modifier.enabled)
                    put("amount", modifier.amount.toDouble())
                    put("levels", modifier.levels)
                    put("count", modifier.count)
                    put("axis", modifier.axis)
                })
            }
            jo.put("modifiers", modifierArr)

            o.lightData?.let { ld ->
                jo.put("lightData", JSONObject().apply {
                    put("type", ld.type.name)
                    put("colorArgb", ld.colorArgb)
                    put("intensity", ld.intensity.toDouble())
                    put("distance", ld.distance.toDouble())
                    put("castShadows", ld.castShadows)
                })
            }

            o.cameraData?.let { cd ->
                jo.put("cameraData", JSONObject().apply {
                    put("isOrthographic", cd.isOrthographic)
                    put("fovDeg", cd.fovDeg.toDouble())
                    put("focalLengthMm", cd.focalLengthMm.toDouble())
                    put("orthoSize", cd.orthoSize.toDouble())
                    put("nearPlane", cd.nearPlane.toDouble())
                    put("farPlane", cd.farPlane.toDouble())
                    put("dof", cd.depthOfFieldEnabled)
                    put("focusDistance", cd.focusDistance.toDouble())
                })
            }
            objArr.put(jo)
        }
        root.put("objects", objArr)

        // Animation
        val anim = scene.animation
        val jAnim = JSONObject().apply {
            put("currentFrame", anim.currentFrame)
            put("startFrame", anim.startFrame)
            put("endFrame", anim.endFrame)
            put("fps", anim.fps)
            put("loop", anim.loop)
            val trackArr = JSONArray()
            for ((objId, track) in anim.tracks) {
                val kfArr = JSONArray()
                for (kf in track.keyframes) {
                    kfArr.put(JSONObject().apply {
                        put("id", kf.id)
                        put("frame", kf.frame)
                        put("property", kf.property.name)
                        put("value", vec3Json(kf.value))
                        put("interpolation", kf.interpolation.name)
                    })
                }
                trackArr.put(JSONObject().apply {
                    put("objectId", objId)
                    put("keyframes", kfArr)
                })
            }
            put("tracks", trackArr)
        }
        root.put("animation", jAnim)
        return root.toString()
    }

    fun decode(jsonStr: String): SceneState {
        val root = JSONObject(jsonStr)
        val collections = mutableListOf<SceneCollection>()
        root.optJSONArray("collections")?.let { arr ->
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                collections.add(
                    SceneCollection(
                        id = c.getString("id"),
                        name = c.getString("name"),
                        visible = c.optBoolean("visible", true),
                        expanded = c.optBoolean("expanded", true)
                    )
                )
            }
        }
        if (collections.isEmpty()) collections.add(SceneCollection(id = "col_default", name = "Cena Principal"))

        val materials = mutableListOf<MaterialData>()
        root.optJSONArray("materials")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                materials.add(
                    MaterialData(
                        id = m.getString("id"),
                        name = m.getString("name"),
                        colorArgb = m.optLong("colorArgb", 0xFF9BA7B8L),
                        roughness = m.optDouble("roughness", 0.5).toFloat(),
                        metallic = m.optDouble("metallic", 0.1).toFloat(),
                        opacity = m.optDouble("opacity", 1.0).toFloat(),
                        emissiveStrength = m.optDouble("emissiveStrength", 0.0).toFloat(),
                        textureType = runCatching { ProceduralTextureType.valueOf(m.optString("textureType", "NONE")) }
                            .getOrDefault(ProceduralTextureType.NONE),
                        customTextureUri = m.optString("customTextureUri").takeIf { it.isNotEmpty() && it != "null" },
                        uvScale = parseVec2(m.optJSONArray("uvScale"), Vec2(1f, 1f)),
                        uvOffset = parseVec2(m.optJSONArray("uvOffset"), Vec2(0f, 0f))
                    )
                )
            }
        }

        val objects = mutableListOf<SceneObject>()
        root.optJSONArray("objects")?.let { arr ->
            for (i in 0 until arr.length()) {
                val jo = arr.getJSONObject(i)
                val type = runCatching { SceneObjectType.valueOf(jo.getString("type")) }.getOrDefault(SceneObjectType.MESH)
                val mesh = jo.optJSONObject("mesh")?.let { jm ->
                    val vArr = jm.getJSONArray("vertices")
                    val verts = mutableListOf<Vec3>()
                    var vi = 0
                    while (vi + 2 < vArr.length()) {
                        verts.add(Vec3(vArr.getDouble(vi).toFloat(), vArr.getDouble(vi + 1).toFloat(), vArr.getDouble(vi + 2).toFloat()))
                        vi += 3
                    }
                    val fArr = jm.getJSONArray("faces")
                    val faces = mutableListOf<MeshFace>()
                    for (fi in 0 until fArr.length()) {
                        val jf = fArr.getJSONArray(fi)
                        val idxs = List(jf.length()) { jf.getInt(it) }
                        faces.add(MeshFace(idxs))
                    }
                    EditableMesh(vertices = verts, faces = faces, smoothShading = jm.optBoolean("smoothShading", false))
                }
                val modifiers = mutableListOf<MeshModifier>()
                jo.optJSONArray("modifiers")?.let { modifierArray ->
                    for (mi in 0 until modifierArray.length()) {
                        val item = modifierArray.optJSONObject(mi) ?: continue
                        val type = runCatching { ModifierType.valueOf(item.optString("type")) }.getOrNull() ?: continue
                        modifiers.add(
                            MeshModifier(
                                id = item.optString("id").takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString(),
                                type = type,
                                enabled = item.optBoolean("enabled", true),
                                amount = item.optDouble("amount", 0.08).toFloat(),
                                levels = item.optInt("levels", 1).coerceIn(1, 2),
                                count = item.optInt("count", 2).coerceIn(2, 8),
                                axis = item.optInt("axis", 0).coerceIn(0, 2)
                            )
                        )
                    }
                }
                val light = jo.optJSONObject("lightData")?.let { ld ->
                    LightData(
                        type = runCatching { LightType.valueOf(ld.optString("type", "DIRECTIONAL")) }.getOrDefault(LightType.DIRECTIONAL),
                        colorArgb = ld.optLong("colorArgb", 0xFFFFF8EEL),
                        intensity = ld.optDouble("intensity", 1.2).toFloat(),
                        distance = ld.optDouble("distance", 12.0).toFloat(),
                        castShadows = ld.optBoolean("castShadows", true)
                    )
                }
                val cam = jo.optJSONObject("cameraData")?.let { cd ->
                    CameraData(
                        isOrthographic = cd.optBoolean("isOrthographic", false),
                        fovDeg = cd.optDouble("fovDeg", 42.0).toFloat(),
                        focalLengthMm = cd.optDouble("focalLengthMm", 38.0).toFloat(),
                        orthoSize = cd.optDouble("orthoSize", 4.5).toFloat(),
                        nearPlane = cd.optDouble("nearPlane", 0.1).toFloat(),
                        farPlane = cd.optDouble("farPlane", 120.0).toFloat(),
                        depthOfFieldEnabled = cd.optBoolean("dof", false),
                        focusDistance = cd.optDouble("focusDistance", 5.0).toFloat()
                    )
                }
                objects.add(
                    SceneObject(
                        id = jo.getString("id"),
                        name = jo.getString("name"),
                        type = type,
                        collectionId = jo.optString("collectionId", "col_default"),
                        transform = Transform(
                            position = parseVec3(jo.optJSONArray("position"), Vec3.ZERO),
                            rotationDeg = parseVec3(jo.optJSONArray("rotationDeg"), Vec3.ZERO),
                            scale = parseVec3(jo.optJSONArray("scale"), Vec3.ONE),
                            pivot = parseVec3(jo.optJSONArray("pivot"), Vec3.ZERO)
                        ),
                        visible = jo.optBoolean("visible", true),
                        locked = jo.optBoolean("locked", false),
                        mesh = mesh,
                        materialId = jo.optString("materialId", com.example.materials.MaterialLibrary.DEFAULT_ID),
                        lightData = light,
                        cameraData = cam,
                        modifiers = modifiers
                    )
                )
            }
        }

        val tracks = mutableMapOf<String, ObjectAnimationTrack>()
        val jAnim = root.optJSONObject("animation")
        jAnim?.optJSONArray("tracks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val t = arr.getJSONObject(i)
                val objId = t.getString("objectId")
                val kfs = mutableListOf<Keyframe>()
                val kfArr = t.getJSONArray("keyframes")
                for (ki in 0 until kfArr.length()) {
                    val jk = kfArr.getJSONObject(ki)
                    kfs.add(
                        Keyframe(
                            id = jk.getString("id"),
                            frame = jk.getInt("frame"),
                            property = runCatching { KeyframeProperty.valueOf(jk.getString("property")) }.getOrDefault(KeyframeProperty.POSITION),
                            value = parseVec3(jk.optJSONArray("value"), Vec3.ZERO),
                            interpolation = runCatching { InterpolationType.valueOf(jk.getString("interpolation")) }.getOrDefault(InterpolationType.EASE_IN_OUT)
                        )
                    )
                }
                tracks[objId] = ObjectAnimationTrack(objId, kfs)
            }
        }

        val activeObjId = root.optString("activeObjectId").takeIf { it.isNotEmpty() && it != "null" }
        return SceneState(
            projectId = root.optString("projectId", java.util.UUID.randomUUID().toString()),
            projectName = root.optString("projectName", "Projeto"),
            collections = collections,
            objects = objects,
            materials = if (materials.isNotEmpty()) materials else com.example.materials.MaterialLibrary.presets,
            selectedObjectIds = activeObjId?.let { setOf(it) } ?: emptySet(),
            activeObjectId = activeObjId,
            activeCameraObjectId = root.optString("activeCameraObjectId").takeIf { it.isNotEmpty() && it != "null" },
            animation = AnimationState(
                currentFrame = jAnim?.optInt("currentFrame", 0) ?: 0,
                startFrame = jAnim?.optInt("startFrame", 0) ?: 0,
                endFrame = jAnim?.optInt("endFrame", 120) ?: 120,
                fps = jAnim?.optInt("fps", 30) ?: 30,
                isPlaying = false,
                loop = jAnim?.optBoolean("loop", true) ?: true,
                tracks = tracks
            ),
            lastModifiedMs = root.optLong("lastModifiedMs", System.currentTimeMillis())
        )
    }

    private fun vec3Json(v: Vec3) = JSONArray().put(v.x.toDouble()).put(v.y.toDouble()).put(v.z.toDouble())
    private fun vec2Json(v: Vec2) = JSONArray().put(v.x.toDouble()).put(v.y.toDouble())

    private fun parseVec3(arr: JSONArray?, fallback: Vec3): Vec3 =
        if (arr != null && arr.length() >= 3) Vec3(arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat(), arr.getDouble(2).toFloat())
        else fallback

    private fun parseVec2(arr: JSONArray?, fallback: Vec2): Vec2 =
        if (arr != null && arr.length() >= 2) Vec2(arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat())
        else fallback
}
