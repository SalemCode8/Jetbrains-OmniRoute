package dev.omniroute.jetbrains.acp

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermissions

class AcpCredentialInstaller {
    fun install(apiKey: String?, keyFile: Path): Boolean {
        val normalized = apiKey?.trim().orEmpty()
        if (normalized.isEmpty()) return false
        Files.createDirectories(keyFile.parent)
        Files.writeString(keyFile, normalized)
        if (Files.getFileStore(keyFile).supportsFileAttributeView(PosixFileAttributeView::class.java)) {
            Files.setPosixFilePermissions(keyFile, PosixFilePermissions.fromString("rw-------"))
        }
        return true
    }
}
