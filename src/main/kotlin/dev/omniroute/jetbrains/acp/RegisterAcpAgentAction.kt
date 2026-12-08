package dev.omniroute.jetbrains.acp

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.Messages
import dev.omniroute.jetbrains.settings.OmniRouteCredentials
import dev.omniroute.jetbrains.settings.OmniRouteSettings
import java.nio.file.Path
import java.nio.file.Paths

class RegisterAcpAgentAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val settings = OmniRouteSettings.getInstance().state
        val configFile = Paths.get(System.getProperty("user.home"), ".jetbrains", "acp.json")
        val keyFile = Paths.get(System.getProperty("user.home"), ".omniroute", "acp-api-key")
        val confirmation = Messages.showYesNoDialog(
            event.project,
            "Register OmniRoute in JetBrains AI Agents?\n\n" +
                "This updates:\n$configFile\n\n" +
                "It also copies the OmniRoute API key from Password Safe to:\n$keyFile\n" +
                "Owner-only permissions are applied where supported.",
            "Register OmniRoute ACP Agent",
            "Register",
            "Cancel",
            Messages.getWarningIcon(),
        )
        if (confirmation != Messages.YES) return

        try {
            val libDir = pluginLibDir()
            val javaExecutable = Paths.get(
                System.getProperty("java.home"),
                "bin",
                if (System.getProperty("os.name").lowercase().contains("windows")) "java.exe" else "java",
            )
            val keyInstalled = AcpCredentialInstaller().install(OmniRouteCredentials.getApiKey(), keyFile)
            val acpLibDir = libDir.parent.resolve("acp-lib")
            val classpath = listOf(libDir.resolve("*"), acpLibDir.resolve("*"))
                .joinToString(java.io.File.pathSeparator)
            val backup = AcpConfigInstaller().install(
                configFile = configFile,
                entry = AcpAgentEntry(
                    command = javaExecutable.toString(),
                    args = listOf(
                        "-cp",
                        classpath,
                        "dev.omniroute.jetbrains.acp.AcpMain",
                    ),
                    env = buildMap {
                        put("OMNIROUTE_BASE_URL", settings.baseUrl)
                        put("OMNIROUTE_MODEL", settings.defaultModel)
                        put("OMNIROUTE_API_KEY_FILE", keyFile.toString())
                    },
                ),
            )
            Messages.showInfoMessage(
                event.project,
                "OmniRoute ACP agent registered.\n\n" +
                    (backup?.let { "Backup: $it\n" } ?: "") +
                    (if (keyInstalled) "API key file updated.\n" else "No API key was stored; set one in OmniRoute settings if your server requires it.\n") +
                    "\nRestart the IDE, then select OmniRoute in the AI Agents selector.",
                "OmniRoute ACP Agent",
            )
        } catch (error: Throwable) {
            Messages.showErrorDialog(
                event.project,
                "Could not register OmniRoute ACP agent: ${error.message ?: error.javaClass.simpleName}",
                "OmniRoute ACP Agent",
            )
        }
    }

    private fun pluginLibDir(): Path {
        val location = Paths.get(AcpMain::class.java.protectionDomain.codeSource.location.toURI())
        val base = if (java.nio.file.Files.isDirectory(location)) location else location.parent
        if (base.fileName?.toString() == "lib") return base
        val lib = base.resolve("lib")
        return if (java.nio.file.Files.isDirectory(lib)) lib else base
    }
}
