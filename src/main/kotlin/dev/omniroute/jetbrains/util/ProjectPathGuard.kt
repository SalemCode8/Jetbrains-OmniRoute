package dev.omniroute.jetbrains.util

import java.io.File
import java.nio.file.Files
import java.nio.file.Path

class PathOutsideProjectException(path: String) : IllegalArgumentException("Path is outside the current project: $path")

class ProjectPathGuard(projectRoot: Path) {
    private val root: Path = projectRoot.toAbsolutePath().normalize()

    init {
        require(Files.isDirectory(root)) { "Project root does not exist: $root" }
    }

    fun resolve(projectPath: String): Path {
        require(projectPath.isNotBlank()) { "Path must not be blank" }
        val candidate = root.resolve(projectPath).normalize().toAbsolutePath()
        if (!candidate.startsWith(root)) throw PathOutsideProjectException(projectPath)

        val realRoot = root.toRealPath()
        var existing = candidate
        while (!Files.exists(existing)) {
            existing = existing.parent ?: throw PathOutsideProjectException(projectPath)
        }
        val realExisting = existing.toRealPath()
        if (!realExisting.startsWith(realRoot)) throw PathOutsideProjectException(projectPath)
        return candidate
    }

    fun relativize(path: Path): String {
        val normalized = path.toAbsolutePath().normalize()
        if (!normalized.startsWith(root)) throw PathOutsideProjectException(path.toString())
        return root.relativize(normalized).toString().replace(File.separatorChar, '/')
    }

    fun rootPath(): Path = root
}
