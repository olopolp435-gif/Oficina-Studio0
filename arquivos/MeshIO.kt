package com.example.importexport

import android.util.Base64
import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import com.example.modeling.ModelingOps
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

enum class ExportFormat(val extension: String, val label: String, val mimeType: String) {
    OBJ("obj", "Wavefront OBJ (.obj)", "text/plain"),
    STL("stl", "STL 3D Print (.stl)", "application/octet-stream"),
    GLTF("gltf", "glTF 2.0 (.gltf)", "model/gltf+json"),
    GLB("glb", "glTF Binário / Roblox (.glb)", "model/gltf-binary"),
    F3D("f3d", "Projeto Forge3D (.f3d)", "application/json"),
    RBXMX("rbxmx", "Animação Roblox R6 (.rbxmx)", "application/xml")
}

/**
 * Real geometry exporters & importers for OBJ, STL, glTF 2.0, and binary GLB.
 * Includes Roblox Studio optimization (decimation, scale normalization, material PBR preservation).
 */
object MeshIO {

    // -------- OBJ --------
    fun exportOBJ(scene: SceneState, scaleFactor: Float = 1f): String {
        val sb = StringBuilder()
        sb.append("# Exported by Forge3D\n")
        var vertOffset = 1
        var uvOffset = 1
        for (obj in scene.objects) {
            if (obj.type != SceneObjectType.MESH || !obj.visible || obj.evaluatedMesh == null) continue
            sb.append("o ").append(obj.name.replace(" ", "_")).append('\n')
            val model = obj.transform.toMatrix()
            val mesh = obj.evaluatedMesh ?: continue
            for (v in mesh.vertices) {
                val w = model.transformPoint(v) * scaleFactor
                sb.append(String.format(Locale.US, "v %.5f %.5f %.5f\n", w.x, w.y, w.z))
            }
            val uvs = mutableListOf<Vec2>()
            for (f in mesh.faces) {
                val uvIdx = mutableListOf<Int>()
                f.vertexIndices.forEachIndexed { idx, vi ->
                    val t = f.uvs.getOrElse(idx) {
                        val v = mesh.vertices[vi]
                        Vec2(v.x * 0.5f + 0.5f, v.z * 0.5f + 0.5f)
                    }
                    uvs.add(t)
                    uvIdx.add(uvOffset + uvs.lastIndex)
                }
                for (t in uvs.takeLast(f.vertexIndices.size)) {
                    sb.append(String.format(Locale.US, "vt %.5f %.5f\n", t.x, t.y))
                }
                sb.append("f")
                f.vertexIndices.forEachIndexed { idx, vi ->
                    sb.append(' ').append(vertOffset + vi).append('/').append(uvIdx[idx])
                }
                sb.append('\n')
            }
            vertOffset += mesh.vertexCount
            uvOffset += uvs.size
        }
        return sb.toString()
    }

    fun importOBJ(text: String, defaultName: String = "Imported_OBJ"): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val uvs = mutableListOf<Vec2>()
        val faces = mutableListOf<MeshFace>()

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    verts.add(Vec3(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
                }
                "vt" -> if (parts.size >= 3) {
                    uvs.add(Vec2(parts[1].toFloat(), parts[2].toFloat()))
                }
                "f" -> if (parts.size >= 4) {
                    val idxs = mutableListOf<Int>()
                    val fuvs = mutableListOf<Vec2>()
                    for (i in 1 until parts.size) {
                        val tokens = parts[i].split("/")
                        val vRaw = tokens[0].toIntOrNull() ?: continue
                        val vi = if (vRaw > 0) vRaw - 1 else verts.size + vRaw
                        if (vi in verts.indices) {
                            idxs.add(vi)
                            val tRaw = tokens.getOrNull(1)?.toIntOrNull()
                            if (tRaw != null) {
                                val ti = if (tRaw > 0) tRaw - 1 else uvs.size + tRaw
                                if (ti in uvs.indices) fuvs.add(uvs[ti])
                            }
                        }
                    }
                    if (idxs.size >= 3) faces.add(MeshFace(idxs, fuvs))
                }
            }
        }
        return EditableMesh(vertices = verts, faces = faces)
    }

    // -------- STL (Binary) --------
    fun exportSTLBinary(scene: SceneState, scaleFactor: Float = 1f): ByteArray {
        data class Tri(val n: Vec3, val a: Vec3, val b: Vec3, val c: Vec3)
        val tris = mutableListOf<Tri>()
        for (obj in scene.objects) {
            if (obj.type != SceneObjectType.MESH || !obj.visible || obj.mesh == null) continue
            val mat = obj.transform.toMatrix()
            val mesh = obj.evaluatedMesh ?: continue
            for (f in mesh.faces) {
                val idxs = f.vertexIndices
                if (idxs.size < 3) continue
                for (i in 1 until idxs.size - 1) {
                    val a = mat.transformPoint(mesh.vertices[idxs[0]]) * scaleFactor
                    val b = mat.transformPoint(mesh.vertices[idxs[i]]) * scaleFactor
                    val c = mat.transformPoint(mesh.vertices[idxs[i + 1]]) * scaleFactor
                    val n = (b - a).cross(c - a).normalized()
                    tris.add(Tri(n, a, b, c))
                }
            }
        }
        val buf = ByteBuffer.allocate(84 + tris.size * 50).order(ByteOrder.LITTLE_ENDIAN)
        val header = "Forge3D Binary STL Export".toByteArray(Charsets.US_ASCII)
        buf.put(header)
        buf.position(80)
        buf.putInt(tris.size)
        for (t in tris) {
            buf.putFloat(t.n.x); buf.putFloat(t.n.y); buf.putFloat(t.n.z)
            buf.putFloat(t.a.x); buf.putFloat(t.a.y); buf.putFloat(t.a.z)
            buf.putFloat(t.b.x); buf.putFloat(t.b.y); buf.putFloat(t.b.z)
            buf.putFloat(t.c.x); buf.putFloat(t.c.y); buf.putFloat(t.c.z)
            buf.putShort(0)
        }
        return buf.array()
    }

    fun importSTL(bytes: ByteArray): EditableMesh {
        val text = String(bytes.take(200).toByteArray(), Charsets.US_ASCII)
        if (text.startsWith("solid ") && String(bytes, Charsets.UTF_8).contains("facet normal")) {
            return importSTLASCII(String(bytes, Charsets.UTF_8))
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 84) return EditableMesh(emptyList(), emptyList())
        buf.position(80)
        val count = buf.int.coerceAtMost((bytes.size - 84) / 50)
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        repeat(count) {
            buf.position(buf.position() + 12) // skip normal
            val base = verts.size
            repeat(3) {
                verts.add(Vec3(buf.float, buf.float, buf.float))
            }
            buf.short // attr
            faces.add(MeshFace(listOf(base, base + 1, base + 2)))
        }
        return EditableMesh(verts, faces)
    }

    private fun importSTLASCII(text: String): EditableMesh {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()
        val loop = mutableListOf<Int>()
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.startsWith("vertex ")) {
                val p = l.split(Regex("\\s+"))
                if (p.size >= 4) {
                    loop.add(verts.size)
                    verts.add(Vec3(p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
                }
            } else if (l.startsWith("endloop")) {
                if (loop.size >= 3) faces.add(MeshFace(loop.toList()))
                loop.clear()
            }
        }
        return EditableMesh(verts, faces)
    }

    // -------- glTF 2.0 & Binary GLB --------
    private fun buildGltfPackage(
        scene: SceneState,
        scaleFactor: Float,
        optimizeForRoblox: Boolean,
        decimationGrid: Float
    ): Pair<JSONObject, ByteArray> {
        val bin = ByteArrayOutputStream()
        val bufferViews = JSONArray()
        val accessors = JSONArray()
        val meshesJson = JSONArray()
        val materialsJson = JSONArray()
        val nodesJson = JSONArray()
        val nodeIndices = JSONArray()

        fun appendBytes(data: ByteArray, target: Int): Int {
            while (bin.size() % 4 != 0) bin.write(0)
            val offset = bin.size()
            bin.write(data)
            val bvIdx = bufferViews.length()
            bufferViews.put(JSONObject().apply {
                put("buffer", 0)
                put("byteOffset", offset)
                put("byteLength", data.size)
                put("target", target)
            })
            return bvIdx
        }

        val matMap = HashMap<String, Int>()
        for (m in scene.materials) {
            matMap[m.id] = materialsJson.length()
            materialsJson.put(JSONObject().apply {
                put("name", m.name)
                put("pbrMetallicRoughness", JSONObject().apply {
                    put("baseColorFactor", JSONArray().put(m.red).put(m.green).put(m.blue).put(m.opacity))
                    put("metallicFactor", m.metallic.toDouble())
                    put("roughnessFactor", m.roughness.toDouble())
                })
                if (m.opacity < 0.99f) put("alphaMode", "BLEND")
            })
        }

        for (obj in scene.objects) {
            if (obj.type != SceneObjectType.MESH || !obj.visible || obj.mesh == null) continue
            val evaluatedMesh = obj.evaluatedMesh ?: continue
            val meshData = if (optimizeForRoblox) {
                ModelingOps.optimizeForTarget(evaluatedMesh, decimationGrid)
            } else evaluatedMesh
            val rb = meshData.buildRenderBuffers()
            if (rb.triangleCount == 0) continue

            val mat4 = obj.transform.toMatrix()
            val posBytes = ByteBuffer.allocate(rb.positions.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            val nrmBytes = ByteBuffer.allocate(rb.normals.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            val uvBytes = ByteBuffer.allocate(rb.uvs.size * 4).order(ByteOrder.LITTLE_ENDIAN)

            var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
            var i = 0
            while (i + 2 < rb.positions.size) {
                val wp = mat4.transformPoint(Vec3(rb.positions[i], rb.positions[i + 1], rb.positions[i + 2])) * scaleFactor
                val wn = mat4.transformVector(Vec3(rb.normals[i], rb.normals[i + 1], rb.normals[i + 2])).normalized()
                if (wp.x < minX) minX = wp.x; if (wp.y < minY) minY = wp.y; if (wp.z < minZ) minZ = wp.z
                if (wp.x > maxX) maxX = wp.x; if (wp.y > maxY) maxY = wp.y; if (wp.z > maxZ) maxZ = wp.z
                posBytes.putFloat(wp.x); posBytes.putFloat(wp.y); posBytes.putFloat(wp.z)
                nrmBytes.putFloat(wn.x); nrmBytes.putFloat(wn.y); nrmBytes.putFloat(wn.z)
                i += 3
            }
            for (u in rb.uvs) uvBytes.putFloat(u)

            val vertCount = rb.triangleCount * 3
            val posBv = appendBytes(posBytes.array(), 34962)
            val nrmBv = appendBytes(nrmBytes.array(), 34962)
            val uvBv = appendBytes(uvBytes.array(), 34962)

            val posAcc = accessors.length()
            accessors.put(JSONObject().apply {
                put("bufferView", posBv); put("componentType", 5126); put("count", vertCount); put("type", "VEC3")
                put("min", JSONArray().put(minX).put(minY).put(minZ))
                put("max", JSONArray().put(maxX).put(maxY).put(maxZ))
            })
            val nrmAcc = accessors.length()
            accessors.put(JSONObject().apply {
                put("bufferView", nrmBv); put("componentType", 5126); put("count", vertCount); put("type", "VEC3")
            })
            val uvAcc = accessors.length()
            accessors.put(JSONObject().apply {
                put("bufferView", uvBv); put("componentType", 5126); put("count", vertCount); put("type", "VEC2")
            })

            val meshIdx = meshesJson.length()
            meshesJson.put(JSONObject().apply {
                put("name", obj.name)
                put("primitives", JSONArray().put(JSONObject().apply {
                    put("attributes", JSONObject().apply {
                        put("POSITION", posAcc)
                        put("NORMAL", nrmAcc)
                        put("TEXCOORD_0", uvAcc)
                    })
                    put("material", matMap[obj.materialId] ?: 0)
                }))
            })
            nodeIndices.put(nodesJson.length())
            nodesJson.put(JSONObject().apply {
                put("name", obj.name)
                put("mesh", meshIdx)
            })
        }

        val binArray = bin.toByteArray()
        val gltf = JSONObject().apply {
            put("asset", JSONObject().apply { put("version", "2.0"); put("generator", "Forge3D Android") })
            put("scene", 0)
            put("scenes", JSONArray().put(JSONObject().apply { put("nodes", nodeIndices) }))
            put("nodes", nodesJson)
            put("meshes", meshesJson)
            put("materials", materialsJson)
            put("bufferViews", bufferViews)
            put("accessors", accessors)
            put("buffers", JSONArray().put(JSONObject().apply { put("byteLength", binArray.size) }))
        }
        return gltf to binArray
    }

    fun exportGLTFJson(scene: SceneState, scaleFactor: Float = 1f): String {
        val (gltf, binBytes) = buildGltfPackage(scene, scaleFactor, optimizeForRoblox = false, decimationGrid = 0.1f)
        val b64 = Base64.encodeToString(binBytes, Base64.NO_WRAP)
        gltf.getJSONArray("buffers").getJSONObject(0).put("uri", "data:application/octet-stream;base64,$b64")
        return gltf.toString(2)
    }

    fun exportGLB(
        scene: SceneState,
        scaleFactor: Float = 1f,
        optimizeForRoblox: Boolean = false,
        decimationGrid: Float = 0.12f
    ): ByteArray {
        val (gltf, binRaw) = buildGltfPackage(scene, scaleFactor, optimizeForRoblox, decimationGrid)
        var jsonBytes = gltf.toString().toByteArray(Charsets.UTF_8)
        while (jsonBytes.size % 4 != 0) jsonBytes += 0x20.toByte()

        var binBytes = binRaw
        while (binBytes.size % 4 != 0) binBytes += 0x00.toByte()

        val totalLen = 12 + 8 + jsonBytes.size + 8 + binBytes.size
        val out = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67) // magic "glTF"
        out.putInt(2)          // version 2
        out.putInt(totalLen)
        // JSON chunk
        out.putInt(jsonBytes.size)
        out.putInt(0x4E4F534A) // "JSON"
        out.put(jsonBytes)
        // BIN chunk
        out.putInt(binBytes.size)
        out.putInt(0x004E4942) // "BIN\0"
        out.put(binBytes)
        return out.array()
    }

    fun importGLBOrGLTF(bytes: ByteArray): EditableMesh? {
        return try {
            val isGlb = bytes.size >= 12 &&
                ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int == 0x46546C67
            val jsonObj: JSONObject
            val binBuffer: ByteArray
            if (isGlb) {
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                bb.position(12)
                val jsonLen = bb.int
                bb.int // JSON chunk type
                val jBytes = ByteArray(jsonLen); bb.get(jBytes)
                jsonObj = JSONObject(String(jBytes, Charsets.UTF_8))
                val binLen = if (bb.remaining() >= 8) bb.int else 0
                if (bb.remaining() >= 4) bb.int
                binBuffer = ByteArray(binLen.coerceAtMost(bb.remaining()))
                bb.get(binBuffer)
            } else {
                jsonObj = JSONObject(String(bytes, Charsets.UTF_8))
                val uri = jsonObj.getJSONArray("buffers").getJSONObject(0).optString("uri", "")
                binBuffer = if (uri.contains("base64,")) {
                    Base64.decode(uri.substringAfter("base64,"), Base64.DEFAULT)
                } else ByteArray(0)
            }

            val accessors = jsonObj.getJSONArray("accessors")
            val bufferViews = jsonObj.getJSONArray("bufferViews")
            val meshes = jsonObj.getJSONArray("meshes")
            val verts = mutableListOf<Vec3>()
            val faces = mutableListOf<MeshFace>()

            for (mi in 0 until meshes.length()) {
                val primitives = meshes.getJSONObject(mi).getJSONArray("primitives")
                for (pi in 0 until primitives.length()) {
                val prim = primitives.getJSONObject(pi)
                if (prim.optInt("mode", 4) != 4) continue // triangles only
                val posAccIdx = prim.getJSONObject("attributes").getInt("POSITION")
                val posAcc = accessors.getJSONObject(posAccIdx)
                val bv = bufferViews.getJSONObject(posAcc.getInt("bufferView"))
                val offset = bv.optInt("byteOffset", 0) + posAcc.optInt("byteOffset", 0)
                val count = posAcc.getInt("count")
                val vBase = verts.size
                val pb = ByteBuffer.wrap(binBuffer).order(ByteOrder.LITTLE_ENDIAN)
                pb.position(offset)
                val stride = bv.optInt("byteStride", 12)
                repeat(count) {
                    pb.position(offset + it * stride)
                    verts.add(Vec3(pb.float, pb.float, pb.float))
                }
                if (prim.has("indices")) {
                    val idxAcc = accessors.getJSONObject(prim.getInt("indices"))
                    val ibv = bufferViews.getJSONObject(idxAcc.getInt("bufferView"))
                    val iOff = ibv.optInt("byteOffset", 0) + idxAcc.optInt("byteOffset", 0)
                    val iCount = idxAcc.getInt("count")
                    val comp = idxAcc.getInt("componentType")
                    val ib = ByteBuffer.wrap(binBuffer).order(ByteOrder.LITTLE_ENDIAN)
                    ib.position(iOff)
                    val rawIdx = IntArray(iCount) {
                        when (comp) {
                            5125 -> ib.int
                            5123 -> ib.short.toInt() and 0xFFFF
                            else -> ib.get().toInt() and 0xFF
                        }
                    }
                    var k = 0
                    while (k + 2 < rawIdx.size) {
                        faces.add(MeshFace(listOf(vBase + rawIdx[k], vBase + rawIdx[k + 1], vBase + rawIdx[k + 2])))
                        k += 3
                    }
                } else {
                    var k = 0
                    while (k + 2 < count) {
                        faces.add(MeshFace(listOf(vBase + k, vBase + k + 1, vBase + k + 2)))
                        k += 3
                    }
                }
                }
            }
            EditableMesh(verts, faces)
        } catch (_: Exception) {
            null
        }
    }
}
