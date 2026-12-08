package dev.omniroute.jetbrains.util

object IgnoredPaths {
    private val ignoredNames = setOf(
        ".git",
        ".hg",
        ".svn",
        ".idea",
        ".gradle",
        ".kotlin",
        "node_modules",
        "build",
        "dist",
        "out",
        "target",
        ".next",
        ".cache",
    )

    fun isIgnored(name: String): Boolean = name in ignoredNames
}
