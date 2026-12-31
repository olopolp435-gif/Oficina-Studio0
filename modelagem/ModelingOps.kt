package com.example.modeling

import com.example.core.Vec2
import com.example.core.Vec3
import com.example.geometry.EdgeKey
import com.example.geometry.EditableMesh
import com.example.geometry.MeshFace
import kotlin.math.abs

enum class ModelingTool(val label: String) {
    EXTRUDE("Extrudar"),
    INSET("Inset"),
    BEVEL("Chanfro (Bevel)"),
    LOOP_CUT("Loop Cut"),
    SUBDIVIDE("Subdividir"),
    MERGE("Mesclar"),
    DISSOLVE("Dissolver"),
    DELETE("Excluir Elem."),
    DUPLICATE("Duplicar Elem."),
    SEPARATE("Separar"),
    BRIDGE("Ponte (Bridge)"),
    FILL("Preencher (Fill)"),
    RECALC_NORMALS("Recalc. Normais"),
    MIRROR("Espelhar X"),
    SMOOTH("Suavizar")
}

/**
 * Real polygonal geometry operations that mutate topology and vertex positions.
 */
object ModelingOps {

    fun extrudeSelectedFaces(mesh: EditableMesh, amount: Float = 0.45f): EditableMesh {
        val targetFaces = if (mesh.selectedFaces.isNotEmpty()) mesh.selectedFaces else setOf(0.coerceAtMost(mesh.faces.lastIndex))
        if (mesh.faces.isEmpty()) return mesh
        val verts = mesh.vertices.toMutableList()
        val faces = mesh.faces.toMutableList()
        val newSelection = mutableSetOf<Int>()

        // Region extrude: neighbouring faces stay welded and walls are built only on the border.
        val region = targetFaces.filter { (faces.getOrNull(it)?.vertexIndices?.size ?: 0) >= 3 }
        val directed = HashSet<Pair<Int, Int>>()
        val normalSum = HashMap<Int, Vec3>()
        for (faceIdx in region) {
            val ids = faces[faceIdx].vertexIndices
            val n = faces[faceIdx].normal(mesh.vertices)
            for (i in ids.indices) {
                directed.add(ids[i] to ids[(i + 1) % ids.size])
                normalSum[ids[i]] = (normalSum[ids[i]] ?: Vec3.ZERO) + n
            }
        }
        val moved = HashMap<Int, Int>()
        for ((old, sum) in normalSum) {
            verts.add(mesh.vertices[old] + sum.normalized() * amount)
            moved[old] = verts.lastIndex
        }
        for (faceIdx in region) {
            val f = mesh.faces[faceIdx]
            faces[faceIdx] = MeshFace(f.vertexIndices.map { moved.getValue(it) }, f.uvs)
            newSelection.add(faceIdx)
            val ids = f.vertexIndices
            for (i in ids.indices) {
                val a = ids[i]
                val b = ids[(i + 1) % ids.size]
                if ((b to a) in directed) continue
                faces.add(
                    MeshFace(
                        listOf(a, b, moved.getValue(b), moved.getValue(a)),
                        listOf(Vec2(0f, 0f), Vec2(1f, 0f), Vec2(1f, 1f), Vec2(0f, 1f))
                    )
                )
            }
        }
        val result = mesh.withVersionBump(vertices = verts, faces = faces, selectedFaces = newSelection)
        // Drop the now unused interior vertices of the region.
        val used = faces.flatMapTo(HashSet()) { it.vertexIndices }
        return if (used.size == verts.size) result
        else compactVertices(result.withVersionBump(selectedVertices = emptySet(), selectedEdges = emptySet()))
    }

    fun insetSelectedFaces(mesh: EditableMesh, factor: Float = 0.28f, depth: Float = 0f): EditableMesh {
        val targetFaces = if (mesh.selectedFaces.isNotEmpty()) mesh.selectedFaces else setOf(0.coerceAtMost(mesh.faces.lastIndex))
        if (mesh.faces.isEmpty()) return mesh
        val verts = mesh.vertices.toMutableList()
        val faces = mesh.faces.toMutableList()
        val newSel = mutableSetOf<Int>()

        for (faceIdx in targetFaces) {
            val f = faces.getOrNull(faceIdx) ?: continue
            if (f.vertexIndices.size < 3) continue
            val center = f.center(verts)
            val normal = f.normal(verts)
            val inner = f.vertexIndices.map { idx ->
                val nv = verts[idx].lerp(center, factor.coerceIn(0.05f, 0.85f)) + normal * depth
                verts.add(nv)
                verts.lastIndex
            }
            faces[faceIdx] = MeshFace(inner, f.uvs)
            newSel.add(faceIdx)
            val count = f.vertexIndices.size
            for (i in 0 until count) {
                val next = (i + 1) % count
                faces.add(MeshFace(listOf(f.vertexIndices[i], f.vertexIndices[next], inner[next], inner[i])))
            }
        }
        return mesh.withVersionBump(vertices = verts, faces = faces, selectedFaces = newSel)
    }

    fun bevelMesh(mesh: EditableMesh, amount: Float = 0.16f, segments: Int = 1): EditableMesh {
        val steps = segments.coerceIn(1, 4)
        var current = mesh
        val stepAmount = (amount / steps).coerceIn(0.04f, 0.35f)
        repeat(steps) { step ->
            val targets = if (current.selectedFaces.isNotEmpty()) current.selectedFaces else current.faces.indices.toSet()
            val verts = current.vertices.toMutableList()
            val newFaces = mutableListOf<MeshFace>()
            val newSel = mutableSetOf<Int>()
            val pushScale = 0.28f * (1f - step * 0.12f)

            for ((idx, f) in current.faces.withIndex()) {
                if (idx !in targets || f.vertexIndices.size < 3) {
                    newFaces.add(f)
                    continue
                }
                val center = f.center(verts)
                val n = f.normal(verts)
                val inner = f.vertexIndices.map { vi ->
                    val p = verts[vi].lerp(center, stepAmount) + n * (stepAmount * pushScale)
                    verts.add(p)
                    verts.lastIndex
                }
                newSel.add(newFaces.size)
                newFaces.add(MeshFace(inner, f.uvs))
                val c = f.vertexIndices.size
                for (i in 0 until c) {
                    val nxt = (i + 1) % c
                    newFaces.add(MeshFace(listOf(f.vertexIndices[i], f.vertexIndices[nxt], inner[nxt], inner[i])))
                }
            }
            current = current.withVersionBump(
                vertices = verts,
                faces = newFaces,
                selectedFaces = if (current.selectedFaces.isNotEmpty()) newSel else emptySet()
            )
        }
        return current
    }

    fun loopCut(mesh: EditableMesh, axisIndex: Int = 1, cuts: Int = 1): EditableMesh {
        val count = cuts.coerceIn(1, 6)
        val (bbMin, bbMax) = mesh.computeBoundingBox()
        val minVal = when (axisIndex) { 0 -> bbMin.x; 1 -> bbMin.y; else -> bbMin.z }
        val maxVal = when (axisIndex) { 0 -> bbMax.x; 1 -> bbMax.y; else -> bbMax.z }
        val span = maxVal - minVal
        if (span < 1e-5f) return mesh

        var current = mesh
        for (cIdx in 1..count) {
            val planeVal = minVal + span * (cIdx.toFloat() / (count + 1).toFloat())
            current = loopCutAtPlane(current, axisIndex, planeVal)
        }
        return current
    }

    private fun loopCutAtPlane(mesh: EditableMesh, axisIndex: Int, planeVal: Float): EditableMesh {
        val verts = mesh.vertices.toMutableList()
        val edgeMidCache = HashMap<EdgeKey, Int>()
        val outFaces = mutableListOf<MeshFace>()

        fun getCut(a: Int, b: Int): Int? {
            val va = verts[a]; val vb = verts[b]
            val da = (when (axisIndex) { 0 -> va.x; 1 -> va.y; else -> va.z }) - planeVal
            val db = (when (axisIndex) { 0 -> vb.x; 1 -> vb.y; else -> vb.z }) - planeVal
            if ((da < -1e-5f && db > 1e-5f) || (da > 1e-5f && db < -1e-5f)) {
                val key = EdgeKey.of(a, b)
                return edgeMidCache.getOrPut(key) {
                    val t = da / (da - db)
                    verts.add(va.lerp(vb, t))
                    verts.lastIndex
                }
            }
            return null
        }

        for (face in mesh.faces) {
            val idxs = face.vertexIndices
            if (idxs.size < 3) continue
            val expanded = mutableListOf<Int>()
            val cuts = mutableListOf<Int>()
            for (i in idxs.indices) {
                val a = idxs[i]
                val b = idxs[(i + 1) % idxs.size]
                expanded.add(a)
                val cut = getCut(a, b)
                if (cut != null) {
                    cuts.add(expanded.size)
                    expanded.add(cut)
                }
            }
            if (cuts.size == 2) {
                val c0 = cuts[0]; val c1 = cuts[1]
                val polyA = expanded.subList(c0, c1 + 1).toList()
                val polyB = (expanded.subList(c1, expanded.size) + expanded.subList(0, c0 + 1)).toList()
                if (polyA.size >= 3) outFaces.add(MeshFace(polyA))
                if (polyB.size >= 3) outFaces.add(MeshFace(polyB))
            } else {
                outFaces.add(face)
            }
        }
        return mesh.withVersionBump(vertices = verts, faces = outFaces)
    }

    fun subdivideAll(mesh: EditableMesh): EditableMesh {
        if (mesh.triangleCount > 12000) return mesh // safety guard for mobile memory
        val verts = mesh.vertices.toMutableList()
        val edgeMid = HashMap<EdgeKey, Int>()
        val outFaces = mutableListOf<MeshFace>()

        fun mid(a: Int, b: Int): Int {
            val key = EdgeKey.of(a, b)
            return edgeMid.getOrPut(key) {
                val m = (verts[a] + verts[b]) * 0.5f
                verts.add(m)
                verts.lastIndex
            }
        }

        for (face in mesh.faces) {
            val idxs = face.vertexIndices
            if (idxs.size == 4) {
                val a = idxs[0]; val b = idxs[1]; val c = idxs[2]; val d = idxs[3]
                val ab = mid(a, b); val bc = mid(b, c); val cd = mid(c, d); val da = mid(d, a)
                val center = (verts[a] + verts[b] + verts[c] + verts[d]) * 0.25f
                val ci = verts.size
                verts.add(center)
                outFaces.add(MeshFace(listOf(a, ab, ci, da)))
                outFaces.add(MeshFace(listOf(ab, b, bc, ci)))
                outFaces.add(MeshFace(listOf(ci, bc, c, cd)))
                outFaces.add(MeshFace(listOf(da, ci, cd, d)))
            } else if (idxs.size == 3) {
                val a = idxs[0]; val b = idxs[1]; val c = idxs[2]
                val ab = mid(a, b); val bc = mid(b, c); val ca = mid(c, a)
                outFaces.add(MeshFace(listOf(a, ab, ca)))
                outFaces.add(MeshFace(listOf(ab, b, bc)))
                outFaces.add(MeshFace(listOf(ca, bc, c)))
                outFaces.add(MeshFace(listOf(ab, bc, ca)))
            } else {
                outFaces.add(face)
            }
        }
        return mesh.withVersionBump(vertices = verts, faces = outFaces)
    }

    fun mergeSelectedVertices(mesh: EditableMesh): EditableMesh {
        val sel = if (mesh.selectedVertices.size >= 2) mesh.selectedVertices else return mesh
        var avg = Vec3.ZERO
        for (idx in sel) avg += mesh.vertices[idx]
        avg /= sel.size.toFloat()
        val keep = sel.minOrNull() ?: return mesh
        val verts = mesh.vertices.toMutableList()
        verts[keep] = avg
        val faces = mesh.faces.mapNotNull { f ->
            val remapped = f.vertexIndices.map { if (it in sel) keep else it }.distinct()
            if (remapped.size >= 3) MeshFace(remapped) else null
        }
        return mesh.withVersionBump(vertices = verts, faces = faces, selectedVertices = setOf(keep))
    }

    fun dissolveSelected(mesh: EditableMesh): EditableMesh {
        if (mesh.selectedFaces.size >= 2) {
            val directed = mesh.selectedFaces.flatMap { fi ->
                val ids = mesh.faces[fi].vertexIndices
                ids.indices.map { ids[it] to ids[(it + 1) % ids.size] }
            }.toSet()
            val border = directed.filter { (a, b) -> (b to a) !in directed }
            val next = border.toMap()
            if (next.size < 3 || next.size != border.size) return mesh
            val ring = mutableListOf(border.first().first)
            while (ring.size < next.size) {
                val v = next[ring.last()] ?: return mesh
                if (v in ring) return mesh // more than one border loop
                ring.add(v)
            }
            val faces = mesh.faces.filterIndexed { i, _ -> i !in mesh.selectedFaces } + MeshFace(ring)
            return mesh.withVersionBump(faces = faces, selectedFaces = emptySet())
        }
        return deleteSelected(mesh)
    }

    fun deleteSelected(mesh: EditableMesh): EditableMesh {
        if (mesh.selectedFaces.isNotEmpty()) {
            val remaining = mesh.faces.filterIndexed { i, _ -> i !in mesh.selectedFaces }
            return mesh.withVersionBump(faces = remaining, selectedFaces = emptySet())
        }
        if (mesh.selectedVertices.isNotEmpty()) {
            val remaining = mesh.faces.filter { f -> f.vertexIndices.none { it in mesh.selectedVertices } }
            return mesh.withVersionBump(faces = remaining, selectedVertices = emptySet())
        }
        if (mesh.selectedEdges.isNotEmpty()) {
            val remaining = mesh.faces.filter { f -> f.edges().none { it in mesh.selectedEdges } }
            return mesh.withVersionBump(faces = remaining, selectedEdges = emptySet())
        }
        return mesh
    }

    fun duplicateSelectedFaces(mesh: EditableMesh, offset: Vec3 = Vec3(0.4f, 0.2f, 0f)): EditableMesh {
        if (mesh.selectedFaces.isEmpty()) return mesh
        val verts = mesh.vertices.toMutableList()
        val faces = mesh.faces.toMutableList()
        val map = HashMap<Int, Int>()
        val newSel = mutableSetOf<Int>()
        for (fi in mesh.selectedFaces) {
            val f = mesh.faces.getOrNull(fi) ?: continue
            val newIdxs = f.vertexIndices.map { vi ->
                map.getOrPut(vi) {
                    verts.add(verts[vi] + offset)
                    verts.lastIndex
                }
            }
            faces.add(MeshFace(newIdxs, f.uvs))
            newSel.add(faces.lastIndex)
        }
        return mesh.withVersionBump(vertices = verts, faces = faces, selectedFaces = newSel)
    }

    /** Separates selected faces into a pair of (remainingMesh, separatedMesh). */
    fun separateSelectedFaces(mesh: EditableMesh): Pair<EditableMesh, EditableMesh>? {
        if (mesh.selectedFaces.isEmpty() || mesh.selectedFaces.size >= mesh.faces.size) return null
        val keptFaces = mutableListOf<MeshFace>()
        val sepFaces = mutableListOf<MeshFace>()
        mesh.faces.forEachIndexed { i, f -> if (i in mesh.selectedFaces) sepFaces.add(f) else keptFaces.add(f) }
        val kept = mesh.withVersionBump(faces = keptFaces, selectedFaces = emptySet())
        val separated = mesh.withVersionBump(faces = sepFaces, selectedFaces = emptySet())
        return compactVertices(kept) to compactVertices(separated)
    }

    fun bridgeSelectedEdges(mesh: EditableMesh): EditableMesh {
        val edges = mesh.selectedEdges.toList()
        if (edges.size < 2) return mesh
        val e0 = edges[0]; val e1 = edges[1]
        val faces = mesh.faces.toMutableList()
        val p = mesh.vertices
        val straight = p[e0.b].distanceTo(p[e1.b]) + p[e0.a].distanceTo(p[e1.a])
        val crossed = p[e0.b].distanceTo(p[e1.a]) + p[e0.a].distanceTo(p[e1.b])
        val ring = if (straight <= crossed) listOf(e0.a, e0.b, e1.b, e1.a) else listOf(e0.a, e0.b, e1.a, e1.b)
        faces.add(MeshFace(ring))
        return mesh.withVersionBump(faces = faces)
    }

    fun fillSelectedVertices(mesh: EditableMesh): EditableMesh {
        val sel = mesh.selectedVertices.toList()
        if (sel.size < 3) return mesh
        var center = Vec3.ZERO
        for (i in sel) center += mesh.vertices[i]
        center /= sel.size.toFloat()
        // Normal of the selection plane, taken from the two most spread directions.
        val axisU = sel.map { mesh.vertices[it] - center }.maxByOrNull { it.lengthSq() } ?: return mesh
        var normal = sel.map { axisU.cross(mesh.vertices[it] - center) }.maxByOrNull { it.lengthSq() } ?: return mesh
        if (normal.lengthSq() < 1e-10f) return mesh
        if (normal.dot(center - mesh.computeCenter()) < 0f) normal = -normal
        val u = axisU.normalized()
        val v = normal.normalized().cross(u)
        val ordered = sel.sortedBy {
            val p = mesh.vertices[it] - center
            kotlin.math.atan2(p.dot(v), p.dot(u))
        }
        val faces = mesh.faces.toMutableList()
        faces.add(MeshFace(ordered))
        return mesh.withVersionBump(faces = faces)
    }

    /** Cuts the mesh with a plane, keeps the side holding most vertices and closes the hole. */
    fun cutByPlane(mesh: EditableMesh, point: Vec3, normal: Vec3): EditableMesh {
        if (normal.lengthSq() < 1e-10f) return mesh
        val n = normal.normalized()
        val eps = 1e-5f
        val raw = mesh.vertices.map { (it - point).dot(n) }
        val above = raw.count { it > eps }
        val below = raw.count { it < -eps }
        if (above == 0 || below == 0) return mesh
        val sign = if (above > below) -1f else 1f // kept side has d <= 0
        val dist = raw.map { if (abs(it) <= eps) 0f else it * sign }

        val verts = mesh.vertices.toMutableList()
        val onPlane = dist.indices.filter { dist[it] == 0f }.toHashSet()
        val cuts = HashMap<EdgeKey, Int>()
        val faces = mutableListOf<MeshFace>()
        for (face in mesh.faces) {
            val ids = face.vertexIndices
            if (ids.none { dist[it] < 0f }) continue
            val out = mutableListOf<Int>()
            for (i in ids.indices) {
                val a = ids[i]
                val b = ids[(i + 1) % ids.size]
                if (dist[a] <= 0f) out.add(a)
                if (dist[a] * dist[b] < 0f) {
                    out.add(cuts.getOrPut(EdgeKey.of(a, b)) {
                        verts.add(mesh.vertices[a].lerp(mesh.vertices[b], dist[a] / (dist[a] - dist[b])))
                        onPlane.add(verts.lastIndex)
                        verts.lastIndex
                    })
                }
            }
            if (out.size >= 3) faces.add(if (out == ids) face else MeshFace(out))
        }

        val directed = HashSet<Pair<Int, Int>>()
        for (f in faces) {
            val ids = f.vertexIndices
            for (i in ids.indices) directed.add(ids[i] to ids[(i + 1) % ids.size])
        }
        // Open edges lying on the plane, reversed so the cap faces outward.
        val next = HashMap<Int, Int>()
        for ((a, b) in directed) {
            if ((b to a) !in directed && a in onPlane && b in onPlane) next[b] = a
        }
        while (next.isNotEmpty()) {
            val first = next.keys.first()
            val ring = mutableListOf<Int>()
            var v = first
            while (true) {
                ring.add(v)
                v = next.remove(v) ?: break
                if (v == first) break
            }
            if (v != first || ring.size < 3) continue
            if (ring.size <= 4) {
                faces.add(MeshFace(ring))
            } else {
                var sum = Vec3.ZERO
                for (i in ring) sum += verts[i]
                verts.add(sum / ring.size.toFloat())
                val center = verts.lastIndex
                for (i in ring.indices) faces.add(MeshFace(listOf(ring[i], ring[(i + 1) % ring.size], center)))
            }
        }
        return compactVertices(
            mesh.withVersionBump(
                vertices = verts, faces = faces,
                selectedVertices = emptySet(), selectedEdges = emptySet(), selectedFaces = emptySet()
            )
        )
    }

    fun recalculateNormalsOutward(mesh: EditableMesh): EditableMesh {
        val center = mesh.computeCenter()
        val fixed = mesh.faces.map { f ->
            val fc = f.center(mesh.vertices)
            val fn = f.normal(mesh.vertices)
            if (fn.dot(fc - center) < 0f) {
                MeshFace(f.vertexIndices.reversed(), f.uvs.reversed())
            } else f
        }
        return mesh.withVersionBump(faces = fixed)
    }

    fun mirrorX(mesh: EditableMesh): EditableMesh {
        val verts = mesh.vertices.toMutableList()
        val faces = mesh.faces.toMutableList()
        val map = HashMap<Int, Int>()
        val origCount = mesh.vertices.size
        for (i in 0 until origCount) {
            val v = mesh.vertices[i]
            if (abs(v.x) < 0.005f) {
                map[i] = i
            } else {
                verts.add(Vec3(-v.x, v.y, v.z))
                map[i] = verts.lastIndex
            }
        }
        for (f in mesh.faces) {
            val mirrored = f.vertexIndices.map { map[it] ?: it }.reversed()
            faces.add(MeshFace(mirrored, f.uvs.reversed()))
        }
        return mesh.withVersionBump(vertices = verts, faces = faces)
    }

    fun laplacianSmooth(mesh: EditableMesh, factor: Float = 0.35f, iterations: Int = 1): EditableMesh {
        var current = mesh.vertices
        repeat(iterations.coerceIn(1, 5)) {
            val neighbors = Array(current.size) { HashSet<Int>() }
            for (f in mesh.faces) {
                val n = f.vertexIndices.size
                for (i in 0 until n) {
                    val a = f.vertexIndices[i]
                    val b = f.vertexIndices[(i + 1) % n]
                    neighbors[a].add(b)
                    neighbors[b].add(a)
                }
            }
            current = current.mapIndexed { idx, v ->
                val nb = neighbors[idx]
                if (nb.isEmpty()) v
                else {
                    var avg = Vec3.ZERO
                    for (j in nb) avg += current[j]
                    avg /= nb.size.toFloat()
                    v.lerp(avg, factor)
                }
            }
        }
        return mesh.withVersionBump(vertices = current, smoothShading = true)
    }

    fun translateSelection(
        mesh: EditableMesh,
        deltaLocal: Vec3,
        proportional: Boolean = false,
        radius: Float = 1.2f,
        targets: Set<Int>
    ): EditableMesh {
        if (targets.isEmpty()) return mesh
        val verts = mesh.vertices.toMutableList()
        if (!proportional) {
            for (i in targets) if (i in verts.indices) verts[i] = verts[i] + deltaLocal
        } else {
            val anchors = targets.mapNotNull { verts.getOrNull(it) }
            for (i in verts.indices) {
                if (i in targets) {
                    verts[i] = verts[i] + deltaLocal
                } else {
                    val minDist = anchors.minOfOrNull { it.distanceTo(verts[i]) } ?: Float.MAX_VALUE
                    if (minDist < radius) {
                        val w = (1f - minDist / radius).let { it * it * (3f - 2f * it) }
                        verts[i] = verts[i] + deltaLocal * w
                    }
                }
            }
        }
        return mesh.withVersionBump(vertices = verts)
    }

    /** Bake scale & rotation into vertices, leaving Transform reset to identity. */
    fun bakeVertices(mesh: EditableMesh, matrix: com.example.core.Mat4): EditableMesh {
        val baked = mesh.vertices.map { matrix.transformPoint(it) }
        return mesh.withVersionBump(vertices = baked)
    }

    fun compactVertices(mesh: EditableMesh): EditableMesh {
        val used = HashSet<Int>()
        for (f in mesh.faces) used.addAll(f.vertexIndices)
        val map = HashMap<Int, Int>()
        val newVerts = mutableListOf<Vec3>()
        for (i in mesh.vertices.indices) {
            if (i in used) {
                map[i] = newVerts.size
                newVerts.add(mesh.vertices[i])
            }
        }
        val newFaces = mesh.faces.map { f ->
            MeshFace(f.vertexIndices.mapNotNull { map[it] }, f.uvs)
        }
        return mesh.withVersionBump(vertices = newVerts, faces = newFaces)
    }

    /** Simple vertex-cluster decimation for Roblox Studio optimization. */
    fun optimizeForTarget(mesh: EditableMesh, gridSize: Float = 0.14f): EditableMesh {
        if (gridSize <= 0.001f) return mesh
        val buckets = HashMap<Triple<Int, Int, Int>, MutableList<Int>>()
        mesh.vertices.forEachIndexed { i, v ->
            val key = Triple(
                kotlin.math.round(v.x / gridSize).toInt(),
                kotlin.math.round(v.y / gridSize).toInt(),
                kotlin.math.round(v.z / gridSize).toInt()
            )
            buckets.getOrPut(key) { mutableListOf() }.add(i)
        }
        val remap = IntArray(mesh.vertices.size)
        val newVerts = mutableListOf<Vec3>()
        for ((_, group) in buckets) {
            var sum = Vec3.ZERO
            for (vi in group) sum += mesh.vertices[vi]
            val ni = newVerts.size
            newVerts.add(sum / group.size.toFloat())
            for (vi in group) remap[vi] = ni
        }
        val newFaces = mesh.faces.mapNotNull { f ->
            val mapped = f.vertexIndices.map { remap[it] }.distinct()
            if (mapped.size >= 3) MeshFace(mapped) else null
        }
        return mesh.withVersionBump(vertices = newVerts, faces = newFaces)
    }
}
