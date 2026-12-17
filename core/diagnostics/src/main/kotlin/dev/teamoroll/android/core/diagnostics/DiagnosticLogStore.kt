package dev.teamoroll.android.core.diagnostics

import java.io.File

/**
 * Bounded file storage for diagnostics.
 *
 * The newest events live in the main file. Older events rotate into a single
 * backup file. Entry count and byte size are both bounded. File work is
 * synchronized and must be called from a background thread.
 */
class DiagnosticLogStore(
    private val file: File,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    private val lock = Any()
    private val backupFile = File(file.parentFile, file.name + BACKUP_SUFFIX)

    fun load(): List<DiagnosticEntry> = synchronized(lock) {
        readFile(backupFile) + readFile(file)
    }

    fun append(entries: List<DiagnosticEntry>) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            val combined = (readFile(backupFile) + readFile(file) + entries).takeLast(maxEntries)
            write(combined)
        }
    }

    fun clear() {
        synchronized(lock) {
            runCatching { file.delete() }
            runCatching { backupFile.delete() }
        }
    }

    private fun readFile(target: File): List<DiagnosticEntry> {
        if (!target.exists()) return emptyList()
        return runCatching {
            target.readLines(Charsets.UTF_8).mapNotNull(DiagnosticLogCodec::decode)
        }.getOrDefault(emptyList())
    }

    private fun write(entries: List<DiagnosticEntry>) {
        runCatching {
            file.parentFile?.mkdirs()
            val mainLines = mutableListOf<String>()
            val backupLines = mutableListOf<String>()
            var mainBytes = 0L
            var backupBytes = 0L
            var index = entries.lastIndex
            while (index >= 0) {
                val line = DiagnosticLogCodec.encode(entries[index])
                val lineBytes = line.toByteArray(Charsets.UTF_8).size + 1L
                if (mainBytes + lineBytes <= maxBytes || mainLines.isEmpty()) {
                    mainLines += line
                    mainBytes += lineBytes
                } else if (backupBytes + lineBytes <= maxBytes || backupLines.isEmpty()) {
                    backupLines += line
                    backupBytes += lineBytes
                } else {
                    break
                }
                index--
            }
            writeAtomic(file, mainLines.asReversed())
            if (backupLines.isEmpty()) {
                runCatching { backupFile.delete() }
            } else {
                writeAtomic(backupFile, backupLines.asReversed())
            }
        }
    }

    private fun writeAtomic(target: File, lines: List<String>) {
        val content = if (lines.isEmpty()) "" else lines.joinToString("\n", postfix = "\n")
        val temp = File(target.parentFile, target.name + ".tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (target.exists() && !target.delete()) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        } else if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 300
        const val DEFAULT_MAX_BYTES = 256L * 1024L
        private const val BACKUP_SUFFIX = ".1"
    }
}
