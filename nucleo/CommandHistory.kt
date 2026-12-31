package com.example.core

/**
 * Immutable snapshot-based Undo/Redo command history with labeled entries.
 */
data class HistoryEntry<T>(
    val id: Long,
    val label: String,
    val timestampMs: Long,
    val snapshot: T
)

class CommandHistory<T>(private val maxEntries: Int = 40) {
    private val undoStack = ArrayDeque<HistoryEntry<T>>()
    private val redoStack = ArrayDeque<HistoryEntry<T>>()
    private var nextId = 1L

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoEntries: List<HistoryEntry<T>> get() = undoStack.toList().reversed()
    val redoEntries: List<HistoryEntry<T>> get() = redoStack.toList().reversed()

    fun push(label: String, previousState: T) {
        undoStack.addLast(
            HistoryEntry(
                id = nextId++,
                label = label,
                timestampMs = System.currentTimeMillis(),
                snapshot = previousState
            )
        )
        while (undoStack.size > maxEntries) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(currentState: T): Pair<String, T>? {
        if (undoStack.isEmpty()) return null
        val entry = undoStack.removeLast()
        redoStack.addLast(
            HistoryEntry(
                id = nextId++,
                label = entry.label,
                timestampMs = System.currentTimeMillis(),
                snapshot = currentState
            )
        )
        return entry.label to entry.snapshot
    }

    fun redo(currentState: T): Pair<String, T>? {
        if (redoStack.isEmpty()) return null
        val entry = redoStack.removeLast()
        undoStack.addLast(
            HistoryEntry(
                id = nextId++,
                label = entry.label,
                timestampMs = System.currentTimeMillis(),
                snapshot = currentState
            )
        )
        return entry.label to entry.snapshot
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
