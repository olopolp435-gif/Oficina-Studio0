package com.example.modeling

import com.example.core.Vec3
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import kotlin.math.floor
import kotlin.math.max

object Modificadores {
    private fun build(source: EditableMesh, verts: List<Vec3>, faces: List<MeshFace>) = source.withVersionBump(
        vertices = verts, faces = faces, vertexMasks = List(verts.size) { 0f },
        selectedVertices = emptySet(), selectedEdges = emptySet(), selectedFaces = emptySet()
    )

    /** Dá espessura: casca interna invertida e paredes nas bordas abertas. */
    fun solidify(mesh: EditableMesh, thickness: Float = 0.08f): EditableMesh {
        val n = mesh.vertexCount
        val normals = mesh.computeVertexNormals()
        val verts = mesh.vertices + mesh.vertices.mapIndexed { i, v -> v - normals[i] * thickness }
        val faces = mesh.faces.toMutableList()
        mesh.faces.forEach { f -> faces.add(MeshFace(f.vertexIndices.reversed().map { it + n })) }
        val edges = mesh.faces.flatMap { f ->
            val v = f.vertexIndices
            v.indices.map { v[it] to v[(it + 1) % v.size] }
        }
        val all = edges.toHashSet()
        for ((a, b) in edges) if ((b to a) !in all) faces.add(MeshFace(listOf(b, a, a + n, b + n)))
        return build(mesh, verts, faces)
    }

    /** Repete a peça ao longo do eixo local escolhido, com espaçamento relativo. */
    fun array(mesh: EditableMesh, count: Int = 3, axis: Int = 0, relativeOffset: Float = 1.05f): EditableMesh {
        val (lo, hi) = mesh.computeBoundingBox()
        val extent = when (axis.coerceIn(0, 2)) {
            1 -> hi.y - lo.y
            2 -> hi.z - lo.z
            else -> hi.x - lo.x
        }
        val step = max(extent, 0.1f) * relativeOffset.coerceIn(0.1f, 3f)
        val direction = when (axis.coerceIn(0, 2)) {
            1 -> Vec3(0f, step, 0f)
            2 -> Vec3(0f, 0f, step)
            else -> Vec3(step, 0f, 0f)
        }
        val copies = count.coerceIn(2, 8)
        val n = mesh.vertexCount
        val verts = (0 until copies).flatMap { c -> mesh.vertices.map { it + direction * c.toFloat() } }
        val faces = (0 until copies).flatMap { c ->
            mesh.faces.map { f -> MeshFace(f.vertexIndices.map { it + n * c }, f.uvs) }
        }
        return build(mesh, verts, faces)
    }

    /** Blender-style mirror across the object's local origin with seam welding. */
    fun mirror(mesh: EditableMesh, axis: Int, mergeDistance: Float = 0.0001f): EditableMesh {
        if (mesh.vertices.isEmpty()) return mesh
        val safeAxis = axis.coerceIn(0, 2)
        fun coordinate(v: Vec3) = when (safeAxis) { 0 -> v.x; 1 -> v.y; else -> v.z }
        fun reflected(v: Vec3) = when (safeAxis) {
            0 -> Vec3(-v.x, v.y, v.z)
            1 -> Vec3(v.x, -v.y, v.z)
            else -> Vec3(v.x, v.y, -v.z)
        }

        val outVertices = mesh.vertices.toMutableList()
        val mirrorIndex = IntArray(mesh.vertexCount)
        mesh.vertices.forEachIndexed { index, vertex ->
            mirrorIndex[index] = if (kotlin.math.abs(coordinate(vertex)) <= mergeDistance) {
                index
            } else {
                outVertices.add(reflected(vertex))
                outVertices.lastIndex
            }
        }

        val mirroredFaces = mesh.faces.mapNotNull { face ->
            val mirrored = face.vertexIndices.asReversed().map { mirrorIndex[it] }
            // Faces lying entirely on the mirror plane are already present; do not duplicate them.
            if (mirrored.distinct().size < 3 || mirrored.toSet() == face.vertexIndices.toSet()) null
            else MeshFace(mirrored, face.uvs.asReversed())
        }
        return build(mesh, outVertices, mesh.faces + mirroredFaces)
    }

    /** Divide cada face em triângulos (Triangulate do Blender). */
    fun triangulate(mesh: EditableMesh): EditableMesh {
        val faces = mesh.faces.flatMap { f ->
            val v = f.vertexIndices
            (1 until v.size - 1).map { MeshFace(listOf(v[0], v[it], v[it + 1])) }
        }
        return build(mesh, mesh.vertices, faces)
    }

    /** Cria um vértice no centro de cada face (Poke Faces do Blender). */
    fun poke(mesh: EditableMesh): EditableMesh {
        val verts = mesh.vertices.toMutableList()
        val faces = mesh.faces.flatMap { f ->
            val v = f.vertexIndices
            val c = verts.size
            verts.add(f.center(mesh.vertices))
            v.indices.map { MeshFace(listOf(v[it], v[(it + 1) % v.size], c)) }
        }
        return build(mesh, verts, faces)
    }

    /** Reduz polígonos juntando os vértices que caem na mesma célula de uma grade. */
    fun decimate(mesh: EditableMesh, resolution: Int = 20): EditableMesh {
        val (lo, hi) = mesh.computeBoundingBox()
        val cell = max(max(hi.x - lo.x, hi.y - lo.y), max(hi.z - lo.z, 0.001f)) / resolution
        val cells = HashMap<Triple<Int, Int, Int>, Int>()
        val sums = mutableListOf<Vec3>()
        val counts = mutableListOf<Int>()
        val map = IntArray(mesh.vertexCount) { i ->
            val p = mesh.vertices[i] - lo
            val key = Triple(floor(p.x / cell).toInt(), floor(p.y / cell).toInt(), floor(p.z / cell).toInt())
            val id = cells.getOrPut(key) { sums.add(Vec3.ZERO); counts.add(0); sums.lastIndex }
            sums[id] = sums[id] + mesh.vertices[i]
            counts[id] = counts[id] + 1
            id
        }
        val faces = mesh.faces.mapNotNull { f ->
            val v = f.vertexIndices.map { map[it] }.distinct()
            if (v.size >= 3) MeshFace(v) else null
        }.distinctBy { it.vertexIndices.toSet() }
        if (faces.isEmpty()) return mesh
        return build(mesh, sums.mapIndexed { i, s -> s / counts[i].toFloat() }, faces)
    }
}
