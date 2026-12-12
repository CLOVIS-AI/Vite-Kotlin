package opensavvy.gradle.vite.base.tasks

import opensavvy.gradle.vite.base.config.ExternalVitePlugin
import opensavvy.gradle.vite.base.config.ViteConfig
import opensavvy.gradle.vite.base.viteConfig
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Generates the `vite.config.js` file from the values configured in the [vite block][ViteConfig].
 */
@Suppress("LeakingThis")
@DisableCachingByDefault(because = "Not worth caching")
abstract class WriteConfig : DefaultTask() {

	/**
	 * The configuration to write to the file.
	 */
	@get:Nested
	abstract val config: ViteConfig

	/**
	 * The path to the `vite.config.js` file which will be created by this task.
	 *
	 * By default, it is created in the [root][ViteConfig.root] directory.
	 */
	@get:OutputFile
	abstract val configurationFile: RegularFileProperty

	init {
		description = "Generates the vite.config.js file"

		config.setDefaultsFrom(project.viteConfig)
		configurationFile.convention(config.root.map { "$it/vite.config.mjs" }.map { RegularFile { File(it) } })

		// The other configuration values are tracked through the @Nested 'config' property.
		// These two are @Internal there because they are absolute paths, but they are written into the file.
		// Since this task is not cached, absolute paths don't matter here.
		inputs.property("root", config.root.map { it.asFile.absolutePath })
		inputs.property("build.outDir", config.build.outDir.map { it.asFile.absolutePath })
	}

	fun config(block: ViteConfig.() -> Unit) = config.apply(block)

	private fun pluginImport(plugin: ExternalVitePlugin) = if (plugin.isNamedExport)
		"import {${plugin.exportedAs}} from '${plugin.packageName}'"
	else
		"import ${plugin.exportedAs} from '${plugin.packageName}'"

	/**
	 * JavaScript expression for [path], relative to the configuration file when possible.
	 *
	 * Absolute paths must be avoided: the configuration file is an input of cacheable tasks,
	 * and absolute paths would prevent reusing their results from another directory or machine.
	 */
	private fun pathRelativeToConfigurationFile(path: File, configurationDirectory: File): String {
		val relative = try {
			path.relativeTo(configurationDirectory).invariantSeparatorsPath
		} catch (@Suppress("unused") e: IllegalArgumentException) {
			return "'${path.invariantSeparatorsPath}'" // e.g. on another drive
		}

		return "$RESOLVE($CONFIG_DIRECTORY, '${relative.ifEmpty { "." }}')"
	}

	@TaskAction
	fun create() {
		val output = configurationFile.get().asFile

		output.writeText( // language=JavaScript
			"""
			import { fileURLToPath as $FILE_URL_TO_PATH } from 'node:url'
			import { dirname as $DIRNAME, resolve as $RESOLVE } from 'node:path'
			${
				config.plugins.get().joinToString(separator = "\n            ") { pluginImport(it) }
			}

			const $CONFIG_DIRECTORY = $DIRNAME($FILE_URL_TO_PATH(import.meta.url))

			/** @type {import('vite').UserConfig} */
			export default {
				root: '${config.root.get().asFile.relativeTo(configurationFile.get().asFile.parentFile).invariantSeparatorsPath}',
				base: '${config.base.get()}',
				plugins: [
					${
						config.plugins.get()
							.joinToString(separator = ",\n                    ") { "${it.exportedAs}(${it.configuration ?: ""})" }
					},
				],
				publicDir: ${config.publicDir.orNull?.let { "'$it'" } ?: false},
				cacheDir: ${config.cacheDir.orNull?.let { "'$it'" } ?: "'node_modules/.vite'"},
				build: {
					target: '${config.build.target.get()}',
					modulePreload: ${config.build.modulePreload.get()},
					outDir: ${pathRelativeToConfigurationFile(config.build.outDir.get().asFile, output.parentFile)},
				},
				server: {
					host: '${config.server.host.get()}',
					port: ${config.server.port.get()},
					strictPort: ${config.server.strictPort.get()},
					proxy: {
						${
							config.server.proxies.get()
								.joinToString(separator = ",\n\t\t\t") { "'${it.url}': {target: '${it.target}', changeOrigin: ${it.changeOrigin}, ws: ${it.ws}, rewrite: (path) => path.replace(/^\\${it.url}/, '${it.replacePrefixBy ?: it.url}')}" }
						}
					},
					watch: {
						ignored: /.*\.kt/
					}
				},
			}

        """.trimIndent()
		)
	}

	private companion object {
		// Prefixed to avoid conflicts with the names of user plugins
		private const val FILE_URL_TO_PATH = "__viteKotlin_fileURLToPath"
		private const val DIRNAME = "__viteKotlin_dirname"
		private const val RESOLVE = "__viteKotlin_resolve"
		private const val CONFIG_DIRECTORY = "__viteKotlin_configDirectory"
	}
}
