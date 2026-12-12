package opensavvy.gradle.vite.kotlin.tasks

import opensavvy.gradle.vite.base.config.ExternalVitePlugin
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinDependencyHandler
import org.jetbrains.kotlin.gradle.plugin.getKotlinPluginVersion
import org.jetbrains.kotlin.tooling.core.KotlinToolingVersion

internal fun configureDependencies(
	project: Project,
	viteVersion: Provider<String>,
	vitePlugins: Provider<List<ExternalVitePlugin>>,
	targetName: String,
) {
	val kotlin = project.extensions.findByType(KotlinMultiplatformExtension::class.java)
		?: error("Could not find the 'kotlin' block")

	val useNewNpmDsl = project.supportsNewNpmDsl()

	kotlin.sourceSets
		.matching { it.name == "${targetName}Main" }
		.configureEach {
			dependencies {
				val plugins = vitePlugins.get().filterNot { it.isLocal }
				if (useNewNpmDsl) {
					configureDependenciesNew(viteVersion, plugins)
				} else {
					configureDependenciesOld(viteVersion, plugins)
				}
			}
		}
}

private fun Project.supportsNewNpmDsl(): Boolean =
	KotlinToolingVersion(getKotlinPluginVersion()) >= KotlinToolingVersion("2.5.0-Beta2")

private fun KotlinDependencyHandler.configureDependenciesNew(viteVersion: Provider<String>, plugins: List<ExternalVitePlugin>) {
	npmDev("vite", viteVersion)
	for (plugin in plugins) {
		npmDev(plugin.packageName, plugin.version)
	}
}

// In Kotlin Gradle Plugin < 2.5.0-Beta2 npm dependencies must be added to a Gradle scope
@Suppress("DEPRECATION")
private fun KotlinDependencyHandler.configureDependenciesOld(viteVersion: Provider<String>, plugins: List<ExternalVitePlugin>) {
	implementation(devNpm("vite", viteVersion.get()))
	for (plugin in plugins) {
		implementation(devNpm(plugin.packageName, plugin.version))
	}
}
