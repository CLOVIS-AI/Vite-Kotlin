package opensavvy.gradle.vite.base.config

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.intellij.lang.annotations.Language

/**
 * The main configuration block, exposed by the `vite` extension:
 *
 * ```kotlin
 * plugins {
 *     // …
 * }
 *
 * vite {
 *     // …
 * }
 * ```
 */
interface ViteConfig {

	/**
	 * Sets the default values for all configuration fields.
	 */
	fun setDefaults() {
		// Root
		version.convention("8.1.0") // https://www.npmjs.com/package/vite
		autoRewriteIndex.convention(false)
		base.convention("./")
		server.host.convention("localhost")
		server.port.convention(5173)
		server.strictPort.convention(false)
	}

	fun setDefaultsFrom(other: ViteConfig) {
		version.convention(other.version)
		root.convention(other.root)
		autoRewriteIndex.convention(other.autoRewriteIndex)
		base.convention(other.base)
		plugins.convention(other.plugins)
		publicDir.convention(other.publicDir)
		cacheDir.convention(other.cacheDir)
		build.target.convention(other.build.target)
		build.modulePreload.convention(other.build.modulePreload)
		build.outDir.convention(other.build.outDir)
		server.host.convention(other.server.host)
		server.port.convention(other.server.port)
		server.strictPort.convention(other.server.strictPort)
		server.proxies.convention(other.server.proxies)
	}

	fun setDefaultsFrom(other: Provider<out ViteConfig>) {
		version.convention(other.flatMap { it.version })
		root.convention(other.flatMap { it.root })
		autoRewriteIndex.convention(other.flatMap { it.autoRewriteIndex })
		base.convention(other.flatMap { it.base })
		plugins.convention(other.flatMap { it.plugins })
		publicDir.convention(other.flatMap { it.publicDir })
		cacheDir.convention(other.flatMap { it.cacheDir })
		build.target.convention(other.flatMap { it.build.target })
		build.modulePreload.convention(other.flatMap { it.build.modulePreload })
		build.outDir.convention(other.flatMap { it.build.outDir })
		server.host.convention(other.flatMap { it.server.host })
		server.port.convention(other.flatMap { it.server.port })
		server.strictPort.convention(other.flatMap { it.server.strictPort })
		server.proxies.convention(other.flatMap { it.server.proxies })
	}

	/**
	 * The version of the Vite package used by this build.
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     version.set("3.0.0")
	 * }
	 * ```
	 *
	 * ### External resources
	 *
	 * - [List of versions](https://www.npmjs.com/package/vite?activeTab=versions).
	 */
	@get:Input
	@get:Optional
	val version: Property<String>

	/**
	 * Project root directory, where `index.html` is located.
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     root.set(project.layout.projectDirectory.file("index.html"))
	 * }
	 * ```
	 *
	 * ### External resources
	 *
	 * - [Official documentation](https://vitejs.dev/config/shared-options.html#root)
	 */
	@get:Internal
	val root: DirectoryProperty

	/**
	 * Whether to rewrite `<script>` declaration in the `index.html` file to be compatible
	 * with the Vite plugin and Hot Module Replacement. Disabled by default.
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     autoRewriteIndex.set(true)
	 * }
	 * ```
	 *
	 */
	@get:Internal
	val autoRewriteIndex: Property<Boolean>

	/**
	 * Base public path when served in development or production.
	 *
	 * Valid values include:
	 * - Absolute URL pathname, e.g. `/foo/`,
	 * - Full URL, e.g. `https://foo.com/`,
	 * - Empty string or `./` (for embedded deployment).
	 *
	 * ### Example
	 *
	 * To expose the generate website to the `/ui` path instead of the website root, use:
	 * ```kotlin
	 * vite {
	 *     base.set("/ui")
	 * }
	 * ```
	 *
	 * ### External resources
	 *
	 * - [Official documentation](https://vitejs.dev/config/shared-options.html#base)
	 * - [Setting the public base path](https://vitejs.dev/guide/build.html#public-base-path)
	 */
	@get:Input
	@get:Optional
	val base: Property<String>

	/**
	 * The list of Vite plugins from NPM imported by this project.
	 *
	 * To easily add values of this property, we provide the [plugin] helper function.
	 *
	 * For more information on plugins, see [ExternalVitePlugin].
	 */
	@get:Input
	@get:Optional
	val plugins: ListProperty<ExternalVitePlugin>

	/**
	 * Imports a plugin from NPM.
	 *
	 * This is a helper function to add an element to [plugins].
	 * For more information on the different parameters, see [ExternalVitePlugin].
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     plugin("@originjs/vite-plugin-commonjs", "viteCommonJs", "1.0.3")
	 * }
	 * ```
	 */
	fun plugin(
		/** The NPM package name. See [ExternalVitePlugin.packageName]. */
		packageName: String,
		/** The JS symbol exported by the plugin. See [ExternalVitePlugin.exportedAs]. */
		exportedAs: String,
		/** The version of the plugin on NPM. See [ExternalVitePlugin.version]. */
		version: String,
		/** Optional additional configuration. See [ExternalVitePlugin.configuration]. */
		@Language("JavaScript", prefix = "const a = ") configuration: String? = null,
		/** Whether the package uses default or named exports. See [ExternalVitePlugin.isNamedExport]. */
		isNamedExport: Boolean = false,
		/** Whether the packageName points to a local file. See [ExternalVitePlugin.isLocal]. */
		isLocal: Boolean = false
	) {
		plugins.add(
			ExternalVitePlugin(
				exportedAs = exportedAs,
				packageName = packageName,
				version = version,
				configuration = configuration,
				isNamedExport = isNamedExport,
				isLocal = isLocal
			)
		)
	}

	/**
	 * Imports a local file as a Vite [plugin].
	 *
	 * Local plugins are not added to `package.json` and are not downloaded.
	 * For more information, see [ExternalVitePlugin.isLocal].
	 *
	 * This is a helper function to add an element to [plugins].
	 * For more information on the different parameters, see [ExternalVitePlugin].
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     localPlugin("../../../../vite.config.d/myplugin.mjs", "myplugin")
	 * }
	 * ```
	 */
	fun localPlugin(
		/** The path to the `.mjs` file that contains the plugin. See [ExternalVitePlugin.packageName]. */
		path: String,
		/** The JS symbol exported by the plugin. See [ExternalVitePlugin.exportedAs]. */
		exportedAs: String,
		/** The version of the plugin. Local plugins are usually not versioned. See [ExternalVitePlugin.version]. */
		version: String = "*",
		/** Optional additional configuration. See [ExternalVitePlugin.configuration]. */
		@Language("JavaScript", prefix = "const a = ") configuration: String? = null,
		/** Whether the package uses default or named exports. See [ExternalVitePlugin.isNamedExport]. */
		isNamedExport: Boolean = false,
	) {
		plugins.add(
			ExternalVitePlugin(
				exportedAs = exportedAs,
				packageName = path,
				version = version,
				configuration = configuration,
				isNamedExport = isNamedExport,
				isLocal = true,
			)
		)
	}

	/**
	 * Directory to serve as plain static assets. Files in this directory are served at `/` during dev
	 * and copied to the root `outDir` during build, and are always served or copied as-is without transform.
	 *
	 * The value can be either an absolute file system path or a path relative to the project [root].
	 */
	@get:Input
	@get:Optional
	val publicDir: Property<String>

	/**
	 * Directory to save cache files. Files in this directory are pre-bundled deps or some other cache files generated by vite,
	 * which can improve the performance.
	 *
	 * The value can be either an absolute file system path or a path relative to project [root].
	 */
	@get:Input
	@get:Optional
	val cacheDir: Property<String>

	/**
	 * Configuration for Rollup to build the production bundle.
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     build {
	 *         // …
	 *     }
	 * }
	 * ```
	 */
	@get:Nested
	val build: ViteBuildConfig

	fun build(block: ViteBuildConfig.() -> Unit) = build.apply(block)

	/**
	 * Configuration for the development server.
	 *
	 * ### Example
	 *
	 * ```kotlin
	 * vite {
	 *     server {
	 *         // …
	 *     }
	 * }
	 * ```
	 */
	@get:Nested
	val server: ViteServerConfig

	fun server(block: ViteServerConfig.() -> Unit) = server.apply(block)
}
