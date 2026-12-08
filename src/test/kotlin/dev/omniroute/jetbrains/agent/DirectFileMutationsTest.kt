package dev.omniroute.jetbrains.agent

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class DirectFileMutationsTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun `writes and deletes file`() = runTest {
        val mutations = DirectFileMutations()
        val file = root.resolve("nested").resolve("file.txt")

        mutations.writeText(file, "hello")
        assertEquals("hello", Files.readString(file))

        assertTrue(mutations.delete(file))
        assertFalse(Files.exists(file))
    }
}
