package dev.omniroute.jetbrains.agent

import java.time.Instant
import java.util.Collections

class ChangeJournal {
    data class Entry(
        val action: String,
        val path: String,
        val timestamp: Instant = Instant.now(),
    )

    private val entries = Collections.synchronizedList(mutableListOf<Entry>())

    fun record(action: String, path: String) {
        entries += Entry(action, path)
    }

    fun entries(): List<Entry> = synchronized(entries) { entries.toList() }

    fun summary(): String = synchronized(entries) {
        if (entries.isEmpty()) return "No file changes recorded."
        entries.joinToString("\n") { "${it.action}: ${it.path}" }
    }
}
