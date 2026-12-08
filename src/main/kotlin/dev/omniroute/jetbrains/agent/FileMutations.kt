package dev.omniroute.jetbrains.agent

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

interface FileMutations {
    suspend fun writeText(path: Path, content: String)
    suspend fun delete(path: Path): Boolean
}

class DirectFileMutations : FileMutations {
    override suspend fun writeText(path: Path, content: String) {
        Files.createDirectories(path.parent)
        Files.writeString(path, content, StandardCharsets.UTF_8)
    }

    override suspend fun delete(path: Path): Boolean = Files.deleteIfExists(path)
}
