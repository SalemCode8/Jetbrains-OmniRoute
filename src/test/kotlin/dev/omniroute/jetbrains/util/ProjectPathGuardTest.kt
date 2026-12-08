package dev.omniroute.jetbrains.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFileAttributeView

class ProjectPathGuardTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun `resolves path inside project`() {
        val file = root.resolve("src").resolve("Main.kt")
        Files.createDirectories(file.parent)
        Files.writeString(file, "fun main() = Unit")

        val guard = ProjectPathGuard(root)

        assertEquals(file.toAbsolutePath().normalize(), guard.resolve("src/Main.kt"))
        assertEquals("src/Main.kt", guard.relativize(file))
    }

    @Test
    fun `rejects parent traversal`() {
        val guard = ProjectPathGuard(root)

        assertThrows(PathOutsideProjectException::class.java) {
            guard.resolve("../outside.txt")
        }
    }

    @Test
    fun `rejects absolute path outside project`() {
        val guard = ProjectPathGuard(root)

        assertThrows(PathOutsideProjectException::class.java) {
            guard.resolve("/etc/passwd")
        }
    }

    @Test
    fun `rejects symlink escape`() {
        assumeTrue(Files.getFileStore(root).supportsFileAttributeView(PosixFileAttributeView::class.java))
        val outside = Files.createTempDirectory("omniroute-outside")
        val outsideFile = outside.resolve("secret.txt")
        Files.writeString(outsideFile, "secret")
        val link = root.resolve("link.txt")
        Files.createSymbolicLink(link, outsideFile)
        val guard = ProjectPathGuard(root)

        assertThrows(PathOutsideProjectException::class.java) {
            guard.resolve("link.txt")
        }
    }
}
