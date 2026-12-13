package fr.smarquis.playground.buildlogic.utils

import com.gradle.develocity.agent.gradle.DevelocityConfiguration
import fr.smarquis.playground.buildlogic.isCi
import org.gradle.api.initialization.Settings

internal object Develocity {
    fun configure(settings: Settings) = with(settings) {
        val isCi = isCi // shadow the extension: lambdas must not capture Settings (configuration cache)
        extensions.configure(DevelocityConfiguration::class.java) {
            buildScan {
                termsOfUseUrl.set("https://gradle.com/terms-of-service")
                termsOfUseAgree.set("yes")
                publishing.onlyIf { isCi }
                uploadInBackground.set(isCi)
                obfuscation {
                    ipAddresses { it.map { "0.0.0.0" } }
                }
            }
        }
    }
}
