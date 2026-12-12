package opensavvy.gradle.vite.kotlin.tasks

import opensavvy.gradle.vite.kotlin.KotlinVitePlugin
import opensavvy.gradle.vite.kotlin.capitalized
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.isSymbolicLink
import kotlin.io.path.readSymbolicLink

internal fun createCopyTask(project: Project, name: String, sourceTask: String, destination: Provider<Directory>, target: KotlinTarget) {
	val rootBuildDir = project.rootProject.layout.buildDirectory
	val targetName = target.name
	val targetType = if (target.targetName == "wasmJs") "wasm" else "js"

	project.tasks.register(name, CustomIncrementalSyncTask::class.java) {
		group = KotlinVitePlugin.GROUP
		description = "Prepares the Vite working directory"

		val kotlinNodeJsSetup = if (targetType == "js") "kotlinNodeJsSetup" else "kotlinWasmNodeJsSetup"
		dependsOn("${targetName}PackageJson", kotlinNodeJsSetup, sourceTask, "${targetName}ProcessResources")
		mustRunAfter(sourceTask)

		from.from(project.tasks.named(sourceTask))
		from.from(project.tasks.named("${targetName}ProcessResources"))
		destinationDirectory.set(destination.map { it.dir("kotlin").asFile })
		duplicatesStrategy = DuplicatesStrategy.WARN

		val nodeModules = destination.map { Path.of(it.asFile.absolutePath, "node_modules") }
		val realNodeModules = rootBuildDir.dir("${targetType}/node_modules").map { Path.of(it.asFile.absolutePath) }

		outputs.upToDateWhen {
			val link = nodeModules.get()
			when {
				link.isSymbolicLink() -> link.readSymbolicLink() == realNodeModules.get()
				else -> link.exists(LinkOption.NOFOLLOW_LINKS)
			}
		}

		doLast {
			val link = nodeModules.get()
			val real = realNodeModules.get()

			if (link.isSymbolicLink() && link.readSymbolicLink() != real) {
				link.deleteExisting()
			}

			if (!link.exists(LinkOption.NOFOLLOW_LINKS)) {
				Files.createSymbolicLink(
					link,
					real,
				)
			}
		}
	}

	project.tasks.named("clean") {
		dependsOn("clean${name.capitalized()}")
	}
}
