package dev.omniroute.jetbrains.agent

import dev.omniroute.jetbrains.agent.tools.RunCommandTool
import dev.omniroute.jetbrains.settings.OmniRouteConfig
import dev.omniroute.jetbrains.util.ProjectPathGuard
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class RunCommandToolTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun `runs command in project root`() = runTest {
        val context = context(commandEnabled = true)
        val result = RunCommandTool().execute(
            buildJsonObject { put("command", "echo hello") },
            context,
        )

        assertTrue(result.ok)
        assertTrue(result.content.contains("hello"))
        assertTrue(result.content.contains("exitCode: 0"))
    }

    @Test
    fun `fails when command tool disabled`() = runTest {
        val context = context(commandEnabled = false)
        val result = RunCommandTool().execute(
            buildJsonObject { put("command", "echo hello") },
            context,
        )

        assertFalse(result.ok)
        assertTrue(result.content.contains("disabled"))
    }

    private fun context(commandEnabled: Boolean): AgentContext {
        val guard = ProjectPathGuard(root)
        return AgentContext(
            project = null,
            projectRoot = root,
            pathGuard = guard,
            journal = ChangeJournal(),
            config = OmniRouteConfig(
                commandToolEnabled = commandEnabled,
                commandTimeoutSeconds = 5,
                outputLimitChars = 2_000,
            ),
            fileMutations = DirectFileMutations(),
        )
    }
}
