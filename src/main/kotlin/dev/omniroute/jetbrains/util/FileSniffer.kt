package dev.omniroute.jetbrains.util

import java.nio.file.Files
import java.nio.file.Path

object FileSniffer {
    private const val SAMPLE_SIZE = 8 * 1024

    fun isProbablyBinary(path: Path): Boolean {
        if (!Files.isRegularFile(path)) return false
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(SAMPLE_SIZE)
            val read = input.read(buffer)
            if (read <= 0) return false
            for (index in 0 until read) {
                if (buffer[index].toInt() == 0) return true
            }
        }
        return false
    }
}
