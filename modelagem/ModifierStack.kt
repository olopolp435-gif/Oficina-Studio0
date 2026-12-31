package com.example.modeling

import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import com.example.core.Vec3
import kotlin.math.max

enum class ModifierType(val label: String) {
    MIRROR("Mirror"),
    ARRAY("Array"),
    SOLIDIFY("Solidify"),
    BEVEL("Bevel"),
    SUBSURF("Subdivision Surface")
}

data class MeshModifier(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: ModifierType,
    val enabled: Boolean = true,
    val amount: Float = 0.08f,
    val levels: Int = 1,
    val count: Int = 2,
    val axis: Int = 0
)

/**
 * Evaluates a modifier stack without mutating the source mesh.
 * The returned mesh is a disposable preview; Apply Modifiers explicitly bakes it.
 */
object ModifierStack {
    fun evaluate(source: EditableMesh, modifiers: List<MeshModifier>): EditableMesh {
        val active = modifiers.filter { it.enabled }
        if (active.isEmpty()) return source
        var result = source
        for (modifier in active) {
            result = when (modifier.type) {
                ModifierType.MIRROR -> Modificadores.mirror(result, modifier.axis.coerceIn(0, 2))
                ModifierType.ARRAY -> Modificadores.array(result, modifier.count.coerceIn(2, 8), modifier.axis.coerceIn(0, 2))
                ModifierType.SOLIDIFY -> Modificadores.solidify(result, modifier.amount.coerceIn(0.001f, 2f))
                ModifierType.BEVEL -> ModelingOps.bevelMesh(result, modifier.amount.coerceIn(0.005f, 0.45f))
                ModifierType.SUBSURF -> subdivide(result, modifier.levels.coerceIn(1, 2))
            }
            // Keep previews bounded on mobile hardware.
            if (result.triangleCount > 24000) break
        }
        val signature = (31 * source.version + active.hashCode()) and Int.MAX_VALUE
        return result.copy(version = signature)
    }

    private fun subdivide(source: EditableMesh, levels: Int): EditableMesh {
        var mesh = source
        repeat(levels) {
            if (mesh.faces.isEmpty() || mesh.triangleCount > 6000) return@repeat
            mesh = catmullClark(mesh)
        }
        return mesh
    }

    /** One Catmull-Clark pass, including boundary-edge handling. */
    private fun catmullClark(mesh: EditableMesh): EditableMesh {
        val vertices = mesh.vertices
        val faces = mesh.faces
        if (vertices.isEmpty() || faces.isEmpty()) return mesh

        val facePoints = faces.map { it.center(vertices) }
        val edgeFaces = LinkedHashMap<com.example.geometry.EdgeKey, MutableList<Int>>()
        val vertexFaces = Array(vertices.size) { mutableListOf<Int>() }
        val vertexNeighbors = Array(vertices.size) { linkedSetOf<Int>() }
        faces.forEachIndexed { faceIndex, face ->
            val ids = face.vertexIndices
            if (ids.size < 3 || ids.any { it !in vertices.indices }) return@forEachIndexed
            ids.forEachIndexed { i, a ->
                val b = ids[(i + 1) % ids.size]
                val key = com.example.geometry.EdgeKey.of(a, b)
                edgeFaces.getOrPut(key) { mutableListOf() }.add(faceIndex)
                vertexFaces[a].add(faceIndex)
                vertexNeighbors[a].add(b)
                vertexNeighbors[b].add(a)
            }
        }

        val boundaryNeighbors = Array(vertices.size) { mutableListOf<Int>() }
        edgeFaces.forEach { (edge, adjacent) ->
            if (adjacent.size == 1) {
                boundaryNeighbors[edge.a].add(edge.b)
                boundaryNeighbors[edge.b].add(edge.a)
            }
        }

        val outVertices = vertices.toMutableList()
        val updatedOriginals = vertices.indices.map { index ->
            val p = vertices[index]
            val boundary = boundaryNeighbors[index]
            if (boundary.size >= 2) {
                p * 0.75f + (vertices[boundary[0]] + vertices[boundary[1]]) * 0.125f
            } else {
                val adjacentFaces = vertexFaces[index].distinct()
                val neighbors = vertexNeighbors[index].toList()
                val n = neighbors.size
                if (n < 3 || adjacentFaces.isEmpty()) p
                else {
                    var fAvg = Vec3.ZERO
                    adjacentFaces.forEach { fAvg += facePoints[it] }
                    fAvg /= adjacentFaces.size.toFloat()
                    var rAvg = Vec3.ZERO
                    neighbors.forEach { rAvg += (p + vertices[it]) * 0.5f }
                    rAvg /= n.toFloat()
                    (fAvg + rAvg * 2f + p * (n - 3).toFloat()) / n.toFloat()
                }
            }
        }
        updatedOriginals.forEachIndexed { i, point -> outVertices[i] = point }

        val edgePointIndices = HashMap<com.example.geometry.EdgeKey, Int>()
        edgeFaces.forEach { (edge, adjacent) ->
            val a = vertices[edge.a]
            val b = vertices[edge.b]
            val point = if (adjacent.size >= 2) {
                (a + b + facePoints[adjacent[0]] + facePoints[adjacent[1]]) * 0.25f
            } else {
                (a + b) * 0.5f
            }
            outVertices.add(point)
            edgePointIndices[edge] = outVertices.lastIndex
        }

        val facePointIndices = facePoints.map { point ->
            outVertices.add(point)
            outVertices.lastIndex
        }

        val outFaces = mutableListOf<MeshFace>()
        faces.forEachIndexed { faceIndex, face ->
            val ids = face.vertexIndices
            if (ids.size < 3 || ids.any { it !in vertices.indices }) return@forEachIndexed
            for (i in ids.indices) {
                val current = ids[i]
                val next = ids[(i + 1) % ids.size]
                val previous = ids[(i - 1 + ids.size) % ids.size]
                val currentEdge = edgePointIndices[com.example.geometry.EdgeKey.of(current, next)] ?: continue
                val previousEdge = edgePointIndices[com.example.geometry.EdgeKey.of(previous, current)] ?: continue
                outFaces.add(
                    MeshFace(
                        listOf(current, currentEdge, facePointIndices[faceIndex], previousEdge)
                    )
                )
            }
        }
        return mesh.withVersionBump(
            vertices = outVertices,
            faces = outFaces,
            smoothShading = true,
            selectedVertices = emptySet(),
            selectedEdges = emptySet(),
            selectedFaces = emptySet()
        )
    }
}
