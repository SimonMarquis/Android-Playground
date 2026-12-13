package fr.smarquis.playground.buildlogic

import org.gradle.api.initialization.Settings

internal val Settings.isCi: Boolean
    get() = providers.environmentVariable("CI").map(String::toBoolean).getOrElse(false)