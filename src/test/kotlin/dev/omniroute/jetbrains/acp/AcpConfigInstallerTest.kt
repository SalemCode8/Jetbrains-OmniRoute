package dev.omniroute.jetbrains.acp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class AcpConfigInstallerTest {
    @TempDir
    lateinit var dir: Path

    @Test
    fun `creates config with OmniRoute agent`() {
        val configFile = dir.resolve(".jetbrains/acp.json")
        val installer = AcpConfigInstaller()

        val backup = installer.install(
            configFile,
            AcpAgentEntry(
                command = "/usr/bin/java",
                args = listOf("-cp", "/plugin/lib/*", "dev.omniroute.jetbrains.acp.AcpMain"),
                env = mapOf("OMNIROUTE_BASE_URL" to "http://localhost:20128/v1"),
            ),
        )

        assertEquals(null, backup)
        val root = Json.parseToJsonElement(Files.readString(configFile)).jsonObject
        val agent = root["agent_servers"]!!.jsonObject["OmniRoute"]!!.jsonObject
        assertEquals("/usr/bin/java", agent["command"]!!.jsonPrimitive.content)
        assertEquals("http://localhost:20128/v1", agent["env"]!!.jsonObject["OMNIROUTE_BASE_URL"]!!.jsonPrimitive.content)
    }

    @Test
    fun `merges existing agents and creates backup`() {
        val configFile = dir.resolve("acp.json")
        Files.writeString(
            configFile,
            """{"default_mcp_settings":{"use_custom_mcp":true},"agent_servers":{"Other":{"command":"/bin/other"}}}""",
        )
        val installer = AcpConfigInstaller()

        val backup = installer.install(
            configFile,
            AcpAgentEntry(command = "/usr/bin/java", args = emptyList(), env = emptyMap()),
        )

        assertNotNull(backup)
        assertTrue(Files.exists(backup!!))
        val root = Json.parseToJsonElement(Files.readString(configFile)).jsonObject
        val agents = root["agent_servers"]!!.jsonObject
        assertTrue(agents.containsKey("Other"))
        assertTrue(agents.containsKey("OmniRoute"))
        assertEquals("true", root["default_mcp_settings"]!!.jsonObject["use_custom_mcp"]!!.jsonPrimitive.content)
    }
}
