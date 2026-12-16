package fr.smarquis.playground.buildlogic.utils

import assertk.assertThat
import assertk.assertions.containsExactly
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.Aapt2
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import fr.smarquis.playground.buildlogic.PlaygroundProperties
import fr.smarquis.playground.buildlogic.capitalized
import fr.smarquis.playground.buildlogic.dsl.assign
import fr.smarquis.playground.buildlogic.dsl.getByType
import fr.smarquis.playground.buildlogic.dsl.register
import fr.smarquis.playground.buildlogic.playground
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.logging.Logging
import org.gradle.api.problems.Problems
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity.NONE
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.language.base.plugins.LifecycleBasePlugin.VERIFICATION_GROUP
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject
import kotlin.text.RegexOption.MULTILINE

/**
 * Inspired by [android/nowinandroid](https://github.com/android/nowinandroid/blob/main/build-logic/convention/src/main/kotlin/com/google/samples/apps/nowinandroid/Badging.kt).
 *
 * [Increase your app's availability across device types](https://android-developers.googleblog.com/2023/12/increase-your-apps-availability-across-device-types.html)
 */
@Suppress("UnstableApiUsage")
internal object PlaygroundBadging {
    private const val CI_BADGING_TASK_NAME = "ciBadging"
    private const val LOG = "PlaygroundBadging:"

    private val logger = Logging.getLogger(PlaygroundBadging::class.java)

    fun configureRootProject(project: Project): TaskProvider<Task> =
        project.tasks.register(CI_BADGING_TASK_NAME) {
            group = VERIFICATION_GROUP
            description = "Global lifecycle task to run all $CI_BADGING_TASK_NAME tasks."
        }.also {
            PlaygroundGlobalCi.addToGlobalCi(project, it)
        }

    fun configureProject(project: Project) = with(project) {
        pluginManager.withPlugin("com.android.application") {
            createAndroidBadgingTasks()
        }
    }

    private fun Project.createAndroidBadgingTasks(
        android: ApplicationAndroidComponentsExtension = extensions.getByType(),
        properties: PlaygroundProperties = playground(),
    ) = android.onVariants { variant ->
        val capitalizedVariantName = variant.name.capitalized()

        val generateBadging = tasks.register<GenerateBadgingTask>("generate${capitalizedVariantName}Badging") {
            apk = variant.artifacts.get(SingleArtifact.APK_FROM_BUNDLE)
            aapt2 = android.sdkComponents.aapt2.flatMap(Aapt2::executable)
            badging = layout.buildDirectory.file("outputs/apk_from_bundle/${variant.name}/${variant.name}-badging.txt")
        }

        val updateBadgingTask = tasks.register<UpdateBadgingTask>("update${capitalizedVariantName}Badging") {
            generatedBadging = generateBadging.flatMap { it.badging }
            goldenBadging = layout.projectDirectory.file("${variant.name}-badging.txt")
        }

        val checkBadgingTask = tasks.register<CheckBadgingTask>("check${capitalizedVariantName}Badging") {
            goldenBadging = layout.projectDirectory.file("${variant.name}-badging.txt")
            generatedBadging = generateBadging.flatMap { it.badging }
            updateTask = updateBadgingTask.name
            output = layout.buildDirectory.dir("intermediates/$name")
        }

        if (variant.name == properties.ciBadgingVariant.get()) {
            this@PlaygroundBadging.logger.debug("{} Creating CI Badging tasks for project '{}' and variant '{}'", LOG, this, variant.name)
            tasks.register(CI_BADGING_TASK_NAME) {
                group = VERIFICATION_GROUP
                dependsOn(checkBadgingTask)
            }
        }
    }

}

@CacheableTask
internal abstract class GenerateBadgingTask : DefaultTask() {

    @get:PathSensitive(NONE)
    @get:InputFile
    abstract val apk: RegularFileProperty

    @get:PathSensitive(NONE)
    @get:InputFile
    abstract val aapt2: RegularFileProperty

    @get:OutputFile
    abstract val badging: RegularFileProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    init {
        description = "Generates the badging file from the universal APK using the aapt2 executable."
    }

    @TaskAction
    fun taskAction() {
        execOperations.exec {
            commandLine(aapt2.get().asFile.absolutePath, "dump", "badging", apk.get().asFile.absolutePath)
            standardOutput = badging.asFile.get().outputStream()
        }.rethrowFailure().assertNormalExitValue()
        badging.get().asFile.run {
            readText()
                // Filter out `versionCode` & `versionName`
                .replace("""\s*?versionCode='\d+?'""".toRegex(), "")
                .replace("""\s*?versionName='[0-9.]*?'""".toRegex(), "")
                // trim trailing whitespaces, but keep newline at end of file
                .replace("""[^\S\r\n]+$""".toRegex(MULTILINE), "")
                .let(::writeText)
        }
    }
}

/** Not a `Copy` into the project directory, which would declare the whole directory (including `build/`) as its output. */
@DisableCachingByDefault(because = "Not worth caching")
internal abstract class UpdateBadgingTask : DefaultTask() {

    override fun getDescription() = "Copies the generated badging file into the project directory."

    @get:PathSensitive(NONE)
    @get:InputFile
    abstract val generatedBadging: RegularFileProperty

    @get:OutputFile
    abstract val goldenBadging: RegularFileProperty

    @TaskAction
    fun taskAction() {
        generatedBadging.get().asFile.copyTo(goldenBadging.get().asFile, overwrite = true)
    }

}

@Suppress("UnstableApiUsage")
@CacheableTask
internal abstract class CheckBadgingTask : DefaultTask() {

    @get:PathSensitive(NONE)
    @get:InputFile
    abstract val goldenBadging: RegularFileProperty

    @get:PathSensitive(NONE)
    @get:InputFile
    abstract val generatedBadging: RegularFileProperty

    @get:Input
    abstract val updateTask: Property<String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val problems: Problems

    private val problemGroup by lazy { problems.groups.verification.group("Playground") }
    private val badgingChangedProblemId by lazy { problemGroup.problemId("Android badging file changed!") }

    init {
        group = VERIFICATION_GROUP
        description = "Validates the generated badging file against the golden badging file."
    }

    @TaskAction
    fun taskAction() {
        runCatching {
            assertThat(generatedBadging.get().asFile.readLines().filterNot(String::isBlank))
                .containsExactly(*goldenBadging.get().asFile.readLines().filterNot(String::isBlank).toTypedArray())
        }.onFailure {
            val exception = GradleException("Generated Android badging file differs from the golden badging file!")
            exception.initCause(it)
            throw problems.reporter.throwing(exception, badgingChangedProblemId) {
                contextualLabel(exception.message.orEmpty())
                fileLocation(generatedBadging.get().asFile.absolutePath)
                solution("If this change is intended, run the `${updateTask.get()}` task.")
            }
        }
    }

}
