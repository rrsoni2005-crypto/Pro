package com.example.domain.engine

data class HistoryEntry<T>(
    val state: T,
    val label: String
)

class HistoryManager<T>(
    private val maxHistorySize: Int = 50
) {
    private val undoStack = ArrayDeque<HistoryEntry<T>>()
    private val redoStack = ArrayDeque<HistoryEntry<T>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoLabel: String? get() = undoStack.lastOrNull()?.label
    val redoLabel: String? get() = redoStack.lastOrNull()?.label

    fun record(previousState: T, label: String) {
        if (undoStack.size >= maxHistorySize) {
            undoStack.removeFirst()
        }
        undoStack.addLast(HistoryEntry(previousState, label))
        redoStack.clear()
    }

    fun undo(currentState: T): T? {
        val entry = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(HistoryEntry(currentState, entry.label))
        return entry.state
    }

    fun redo(currentState: T): T? {
        val entry = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(HistoryEntry(currentState, entry.label))
        return entry.state
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
