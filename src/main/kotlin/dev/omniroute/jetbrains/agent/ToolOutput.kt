package dev.omniroute.jetbrains.agent

fun String.limitChars(maxLength: Int): String {
    if (maxLength <= 0 || length <= maxLength) return this
    return take(maxLength) + "\n… [truncated ${length - maxLength} characters]"
}
