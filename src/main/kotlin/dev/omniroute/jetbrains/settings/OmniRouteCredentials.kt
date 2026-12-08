package dev.omniroute.jetbrains.settings

import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe

object OmniRouteCredentials {
    private val attributes = CredentialAttributes(generateServiceName("OmniRoute", "api-key"))

    fun getApiKey(): String? = PasswordSafe.instance.getPassword(attributes)

    fun setApiKey(apiKey: String?) {
        val normalized = apiKey?.trim().orEmpty()
        if (normalized.isEmpty()) {
            PasswordSafe.instance.setPassword(attributes, null)
        } else {
            PasswordSafe.instance.setPassword(attributes, normalized)
        }
    }
}
