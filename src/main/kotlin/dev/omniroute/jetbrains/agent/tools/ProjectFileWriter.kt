package dev.omniroute.jetbrains.agent.tools

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.ReadonlyStatusHandler
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

object ProjectFileWriter {
    fun writeText(project: Project, path: Path, content: String) {
        ApplicationManager.getApplication().invokeAndWait {
            WriteCommandAction.runWriteCommandAction(project) {
                val fileSystem = LocalFileSystem.getInstance()
                val virtualFile = fileSystem.refreshAndFindFileByPath(path.toString())
                if (virtualFile != null && virtualFile.isDirectory) {
                    throw IOException("Cannot write text to a directory: $path")
                }
                if (virtualFile != null) {
                    val status = ReadonlyStatusHandler.getInstance(project).ensureFilesWritable(listOf(virtualFile))
                    if (status.hasReadonlyFiles()) throw IOException("File is not writable: $path")
                    val document = FileDocumentManager.getInstance().getDocument(virtualFile)
                    if (document != null) {
                        document.setText(content)
                        FileDocumentManager.getInstance().saveDocument(document)
                    } else {
                        virtualFile.setBinaryContent(content.toByteArray(StandardCharsets.UTF_8))
                    }
                } else {
                    Files.createDirectories(path.parent)
                    Files.writeString(path, content, StandardCharsets.UTF_8)
                    fileSystem.refreshAndFindFileByPath(path.toString())
                }
            }
        }
    }

    fun delete(project: Project, path: Path): Boolean {
        var deleted = false
        ApplicationManager.getApplication().invokeAndWait {
            WriteCommandAction.runWriteCommandAction(project) {
                val fileSystem = LocalFileSystem.getInstance()
                val virtualFile = fileSystem.refreshAndFindFileByPath(path.toString())
                if (virtualFile != null) {
                    val status = ReadonlyStatusHandler.getInstance(project).ensureFilesWritable(listOf(virtualFile))
                    if (status.hasReadonlyFiles()) throw IOException("File is not writable: $path")
                    virtualFile.delete(ProjectFileWriter)
                    deleted = true
                } else if (Files.deleteIfExists(path)) {
                    deleted = true
                    fileSystem.refreshAndFindFileByPath(path.parent.toString())
                }
            }
        }
        return deleted
    }
}
