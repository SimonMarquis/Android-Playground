package fr.smarquis.playground.buildlogic.utils

import com.android.build.api.dsl.SettingsExtension
import com.android.build.gradle.SettingsPlugin
import fr.smarquis.playground.buildlogic.dsl.configure
import fr.smarquis.playground.buildlogic.isCi
import org.gradle.api.initialization.Settings

internal object Android {
    fun configure(settings: Settings) = with (settings) {
        val isCi = isCi // shadow the extension: lambdas must not capture Settings (configuration cache)
        pluginManager.apply(SettingsPlugin::class.java)
        extensions.configure<SettingsExtension> {
            execution {
                profiles {
                    create("ci") {
                        r8 {
                            jvmOptions += listOf("-Xms1g", "-Xmx2g")
                            runInSeparateProcess = true
                        }
                    }
                }
                if (isCi) defaultProfile = "ci"
            }
        }
    }
}
