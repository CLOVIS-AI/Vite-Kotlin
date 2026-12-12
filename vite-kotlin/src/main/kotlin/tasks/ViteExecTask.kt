package opensavvy.gradle.vite.kotlin.tasks

import opensavvy.gradle.vite.base.tasks.ViteExec
import opensavvy.gradle.vite.base.tasks.WriteConfig
import opensavvy.gradle.vite.kotlin.KotlinVitePlugin
import opensavvy.gradle.vite.kotlin.capitalized
import opensavvy.gradle.vite.kotlin.viteBuildDevDir
import opensavvy.gradle.vite.kotlin.viteBuildProdDir
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.Directory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.targets.js.NpmPackageVersion
import org.jetbrains.kotlin.gradle.targets.js.RequiredKotlinJsDependency
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.js.npm.RequiresNpmDependencies
import java.io.File
import javax.inject.Inject

/**
 * A specialization of [ViteExec] that uses the Kotlin Gradle Plugin to download
 * Vite.
 */
@CacheableTask
abstract class KotlinViteExec @Inject constructor(
	process: ExecOperations, targetName: String, private val targetType: String,
) : ViteExec(process), RequiresNpmDependencies {

	@get:Internal
	override val compilation: KotlinJsIrCompilation
		get() {
			val extension = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
			val targetDsl = if (targetType == "js") extension.js() else extension.wasmJs()
			return targetDsl.compilations.getByName(KotlinCompilation.MAIN_COMPILATION_NAME)
		}

	@get:Internal
	override val requiredNpmDependencies: Set<RequiredKotlinJsDependency>
		get() = setOf(NpmPackageVersion("vite", config.version.get()))
			.plus(config.plugins.get().filterNot { it.isLocal }.map {
				NpmPackageVersion(it.packageName, it.version)
			})

	@Internal
	override fun getPath(): String = super<ViteExec>.getPath()

	/**
	 * The lock files of the NPM installation used to run Vite.
	 *
	 * [vitePath] only points to Vite's entry point. The lock files capture the exact versions
	 * of Vite, its plugins and their transitive dependencies, so changing any of them re-runs this task.
	 * Files that don't exist (e.g. `yarn.lock` when using NPM) are ignored.
	 */
	@get:InputFiles
	@get:PathSensitive(PathSensitivity.NAME_ONLY)
	abstract val lockFiles: ConfigurableFileCollection

	/**
	 * The version of Node used to run Vite, as configured in the Kotlin plugin.
	 *
	 * [nodePath] cannot be an input (see KT-78612), so the version is tracked instead.
	 */
	@get:Input
	@get:Optional
	abstract val nodeVersion: Property<String>

	init {
		val kotlinNodeJsSetup = if (targetType == "js") "kotlinNodeJsSetup" else "kotlinWasmNodeJsSetup"
		val kotlinNpmInstall = if (targetType == "js") ":kotlinNpmInstall" else ":kotlinWasmNpmInstall"
		dependsOn(kotlinNodeJsSetup, "${targetName}PackageJson", kotlinNpmInstall)
		group = KotlinVitePlugin.GROUP

		nodePath.set {
			File(NodeJsPlugin.apply(project.rootProject).executable.get())
		}
		nodeVersion.set(NodeJsPlugin.apply(project.rootProject).version)

		val npmProjectDir = project.rootProject.layout.buildDirectory.dir(targetType)
		lockFiles.from(npmProjectDir.map { it.file("yarn.lock") }, npmProjectDir.map { it.file("package-lock.json") })

		// In theory, we should be able to access the Vite path via:
		//     File(compilation.npmProject.require("vite"))
		// However, the configuration cache will initialize all inputs eagerly, and the above line
		// throws if executed before the :kotlinNpmInstall task. Using the line above thus
		// results in a build that crashes after a clean build, but works if a :kotlinNpmInstall is executed
		// by itself first.
		vitePath.set(project.rootProject.layout.buildDirectory.file("${targetType}/node_modules/vite/bin/vite.js"))
	}
}

internal fun createExecTasks(project: Project, vitePrefix: String, target: KotlinTarget) {
	val configureDev: TaskProvider<WriteConfig> = project.tasks.named("${vitePrefix}ConfigureDev", WriteConfig::class.java)
	val configureProd: TaskProvider<WriteConfig> = project.tasks.named("${vitePrefix}ConfigureProd", WriteConfig::class.java)
	val targetName = target.name
	val targetType = if (target.targetName == "wasmJs") "wasm" else "js"

	project.tasks.register("${vitePrefix}Build", KotlinViteExec::class.java, targetName, targetType).configure {
		description = "Builds the production variant of the project"
		dependsOn(configureProd, "${vitePrefix}CompileProd")

		command.set("build")

		config.setDefaultsFrom(configureProd.map { it.config })

		config.root.set(project.viteBuildProdDir(targetName).map { it.dir("kotlin") })
		configurationFile.set(configureProd.flatMap { it.configurationFile })
	}

	project.tasks.register("${vitePrefix}Preview", KotlinViteExec::class.java, targetName, targetType).configure {
		description = "Previews the production variant of the project"
		dependsOn("${vitePrefix}Build")

		command.set("preview")

		config.setDefaultsFrom(configureProd.map { it.config })

		config.root.set(project.viteBuildProdDir(targetName).map { it.dir("kotlin") })
		configurationFile.set(configureProd.flatMap { it.configurationFile })

		// This task serves the outputs of viteBuild, it doesn't produce anything
		outputDirectory.convention(null as Directory?)
		doNotTrackState("Starts the Vite preview server, which runs until it is stopped")
	}

	project.tasks.register("${vitePrefix}Run", KotlinViteExec::class.java, targetName, targetType).configure {
		description = "Hosts the development variant of the project"
		dependsOn(configureDev, "${vitePrefix}CompileDev")

		config.setDefaultsFrom(configureDev.map { it.config })

		config.root.set(project.viteBuildDevDir(targetName).map { it.dir("kotlin") })
		configurationFile.set(configureDev.flatMap { it.configurationFile })

		outputDirectory.convention(null as Directory?)
		doNotTrackState("Starts the Vite development server, which runs until it is stopped")
	}

	project.tasks.named("assemble") {
		dependsOn("${vitePrefix}Build")
	}

	project.tasks.named("clean") {
		dependsOn("clean${vitePrefix.capitalized()}Build", "clean${vitePrefix.capitalized()}Run")
	}
}
