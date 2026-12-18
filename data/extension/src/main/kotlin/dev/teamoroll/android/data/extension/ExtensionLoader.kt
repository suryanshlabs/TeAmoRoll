package dev.teamoroll.android.data.extension

import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionPackageParser
import dev.teamoroll.android.domain.extension.ExtensionStatus
import dev.teamoroll.android.domain.extension.SourceEntry
import dev.teamoroll.android.domain.extension.ContentCategory

/** Outcome of loading one extension APK. Loading never throws. */
data class ExtensionLoadResult(
    val packageInfo: ExtensionPackage,
    val sources: List<SourceEntry>,
    val untrusted: Boolean,
    val error: String? = null,
)

/**
 * Loads a Mihon-compatible extension APK through a [ChildFirstPathClassLoader].
 *
 * Rules:
 * - versionName must carry the `lib-` prefix.
 * - libVersion must be a supported Mihon extension lib version.
 * - The signing hashes must match a trusted repository key.
 * - An untrusted or malformed extension still loads as UNTRUSTED with no
 *   sources registered. It never crashes the app.
 */
class ExtensionLoader(private val parent: ClassLoader) {

    fun load(
        packageName: String,
        versionName: String?,
        versionCode: Long,
        metaData: Map<String, Any?>?,
        apkPath: String,
        trustedSignerHashes: Set<String>,
        signerHashes: Set<String>,
    ): ExtensionLoadResult {
        val parsed = ExtensionPackageParser.parse(packageName, versionName, versionCode, metaData)
        if (parsed == null) {
            Diagnostics.warn(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionLoader",
                code = "EXTENSION_METADATA_INVALID",
                message = "Extension $packageName has invalid metadata.",
            )
            return ExtensionLoadResult(
                packageInfo = untrustedPackage(packageName, versionName, versionCode),
                sources = emptyList(),
                untrusted = true,
                error = "Invalid extension metadata.",
            )
        }

        val versionOk = parsed.versionName.startsWith("lib-")
        val libOk = parsed.libVersion?.let { it in ExtensionPackageParser.SUPPORTED_LIB_VERSIONS } == true
        val trusted = isTrusted(trustedSignerHashes, signerHashes)
        if (!versionOk || !libOk || !trusted) {
            Diagnostics.warn(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionLoader",
                code = "EXTENSION_UNTRUSTED",
                message = "Extension $packageName loaded as UNTRUSTED (versionOk=$versionOk libOk=$libOk trusted=$trusted).",
            )
            return ExtensionLoadResult(
                packageInfo = parsed.copy(status = ExtensionStatus.UNTRUSTED),
                sources = emptyList(),
                untrusted = true,
                error = when {
                    !versionOk -> "versionName must start with lib-."
                    !libOk -> "Unsupported extension lib version."
                    else -> "Signing key is not trusted."
                },
            )
        }

        val loader = runCatching { ChildFirstPathClassLoader(apkPath, parent) }.getOrElse { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionLoader",
                code = "EXTENSION_CLASSLOADER_FAILED",
                message = "Could not create class loader for $packageName",
                throwable = error,
            )
            return ExtensionLoadResult(
                packageInfo = parsed.copy(status = ExtensionStatus.UNTRUSTED),
                sources = emptyList(),
                untrusted = true,
                error = "Could not create extension class loader.",
            )
        }

        val categories = categoriesFor(parsed.sourceClassNames.size)
        val sources = parsed.sourceClassNames.mapIndexedNotNull { index, className ->
            runCatching {
                val clazz = loader.loadClass(className)
                val instance = clazz.getDeclaredConstructor().newInstance()
                when (instance) {
                    is SourceFactory -> instance.createSources().map { source ->
                        SourceEntry(
                            id = "${packageName}:${source.id}",
                            name = source.name,
                            categories = categories,
                            extensionPackageId = packageName,
                        )
                    }
                    is Source -> listOf(
                        SourceEntry(
                            id = "${packageName}:${instance.id}",
                            name = instance.name,
                            categories = categories,
                            extensionPackageId = packageName,
                        ),
                    )
                    else -> emptyList()
                }
            }.getOrElse { error ->
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "ExtensionLoader",
                    code = "EXTENSION_SOURCE_FAILED",
                    message = "Could not load source $className in $packageName",
                    throwable = error,
                )
                emptyList()
            }
        }.flatten()

        val status = if (sources.isEmpty()) ExtensionStatus.UNTRUSTED else ExtensionStatus.INSTALLED
        return ExtensionLoadResult(
            packageInfo = parsed.copy(status = status),
            sources = sources,
            untrusted = status == ExtensionStatus.UNTRUSTED,
            error = if (sources.isEmpty()) "No source could be loaded." else null,
        )
    }

    private fun isTrusted(trustedSignerHashes: Set<String>, signerHashes: Set<String>): Boolean {
        if (trustedSignerHashes.isEmpty()) return true
        val trusted = trustedSignerHashes.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        return signerHashes.any { it.trim().lowercase() in trusted }
    }

    private fun untrustedPackage(packageName: String, versionName: String?, versionCode: Long): ExtensionPackage =
        ExtensionPackage(
            packageName = packageName,
            versionName = versionName.orEmpty(),
            versionCode = versionCode,
            libVersion = null,
            sourceClassNames = emptyList(),
            status = ExtensionStatus.UNTRUSTED,
        )

    private fun categoriesFor(sourceCount: Int): Set<ContentCategory> = emptySet()
}
