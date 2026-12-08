package dev.omniroute.jetbrains.agent.tools

import com.intellij.openapi.project.Project
import dev.omniroute.jetbrains.agent.FileMutations
import java.nio.file.Path

class IdeFileMutations(private val project: Project) : FileMutations {
    override suspend fun writeText(path: Path, content: String) {
        ProjectFileWriter.writeText(project, path, content)
    }

    override suspend fun delete(path: Path): Boolean = ProjectFileWriter.delete(project, path)
}
