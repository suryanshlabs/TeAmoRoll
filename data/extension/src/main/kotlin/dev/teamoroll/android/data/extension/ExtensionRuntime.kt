package dev.teamoroll.android.data.extension

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ContentCategory
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionStatus
import dev.teamoroll.android.domain.extension.SourceEntry
import java.io.File
import java.lang.reflect.Method
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** A source loaded from an extension APK through reflection. */
class LoadedSource(
    val entry: SourceEntry,
    val instance: Any,
    val methods: Map<String, Method>,
)

/** One loaded extension package and its sources. */
data class LoadedExtension(
    val packageInfo: ExtensionPackage,
    val sources: List<LoadedSource>,
    val apkPath: String,
)

/**
 * Loads extension APKs at runtime.
 *
 * The entry class comes from the APK's `teamoroll.extension.CLASS` meta-data,
 * never from a guessed or hardcoded name. A broken or untrusted APK never
 * crashes the app: it is reported as UNTRUSTED with no sources.
 */
@Singleton
class ExtensionRuntime @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val apkStore = ExtensionApkStore(context)
    private val loaded = ConcurrentHashMap<String, LoadedExtension>()

    fun extensionDir(): File = apkStore.extensionDir()

    fun apkFile(packageName: String): File = apkStore.apkFile(packageName)

    fun dexCacheDir(): File = apkStore.dexCacheDir()

    /** Write not-yet-read-only bytes into the extension folder, then lock file and folder. */
    fun installApk(packageName: String, bytes: ByteArray): File = apkStore.install(packageName, bytes)

    fun deleteApk(packageName: String) = apkStore.delete(packageName)

    fun lockExtensionDir() = apkStore.lockDir()

    fun loadedPackages(): List<LoadedExtension> = loaded.values.toList()

    fun loadedSources(): List<LoadedSource> = loaded.values.flatMap { it.sources }

    fun unload(packageName: String) {
        loaded.remove(packageName)
    }

    fun clear() {
        loaded.clear()
    }

    /** Read package metadata from an APK file. Returns null when the APK is invalid. */
    fun readPackageInfo(file: File): android.content.pm.PackageInfo? {
        if (!file.isFile || file.length() == 0L) return null
        return runCatching {
            val flags = PackageManager.GET_META_DATA or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        }.getOrNull()
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    fun signerHashes(file: File): Set<String> {
        val info = readPackageInfo(file) ?: return emptySet()
        val signatures = mutableListOf<ByteArray>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.forEach { signatures.add(it.toByteArray()) }
        }
        if (signatures.isEmpty()) {
            info.signatures?.forEach { signatures.add(it.toByteArray()) }
        }
        return signatures.map { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Load one APK file. Never throws; failures become an UNTRUSTED result. */
    fun loadApk(file: File, trustedSignerHashes: Set<String> = emptySet()): Result<LoadedExtension> = runCatching {
        val info = readPackageInfo(file) ?: error("Not a valid APK file.")
        val packageName = info.packageName.orEmpty()
        if (packageName.isBlank()) error("APK has no package name.")
        val appInfo = info.applicationInfo ?: error("APK has no application info.")
        val metaData = appInfo.metaData ?: android.os.Bundle()
        val className = metaData.getString(META_ENTRY_CLASS)?.trim().orEmpty()
        val versionName = info.versionName.orEmpty()
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        // Android refuses to load a writable dex file. Make sure the APK is read-only.
        if (file.canWrite()) file.setReadOnly()
        val signers = signerHashes(file)
        val trustOk = trustedSignerHashes.isEmpty() ||
            trustedSignerHashes.map { it.trim().lowercase() }.any { it in signers }
        val versionOk = versionName.startsWith("lib-")
        val sha = sha256(file)

        if (className.isBlank() || !versionOk || !trustOk) {
            val reason = when {
                className.isBlank() -> "APK has no teamoroll.extension.CLASS metadata."
                !versionOk -> "versionName must start with lib-."
                else -> "Signing key is not trusted."
            }
            Diagnostics.warn(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionRuntime",
                code = "EXTENSION_UNTRUSTED",
                message = "Extension $packageName loaded as UNTRUSTED: $reason",
            )
            val pkg = ExtensionPackage(
                packageName = packageName,
                versionName = versionName,
                versionCode = versionCode,
                libVersion = 1.6,
                sourceClassNames = emptyList(),
                status = ExtensionStatus.UNTRUSTED,
                signingKeyHashes = signers,
                sha256 = sha,
            )
            val ext = LoadedExtension(pkg, emptyList(), file.absolutePath)
            loaded[packageName] = ext
            return@runCatching ext
        }

        val loader = ChildFirstPathClassLoader(file.absolutePath, javaClass.classLoader, dexCacheDir())
        val sources = runCatching {
            val clazz = loader.loadClass(className)
            val factory = clazz.getDeclaredConstructor().newInstance()
            val create = clazz.methods.firstOrNull { it.name == "createSources" && it.parameterCount == 0 }
                ?: error("Entry class $className has no createSources() method.")
            @Suppress("UNCHECKED_CAST")
            val instances = create.invoke(factory) as? List<Any> ?: emptyList()
            instances.mapNotNull { instance -> toLoadedSource(packageName, versionName, instance) }
        }.getOrElse { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionRuntime",
                code = "EXTENSION_LOAD_FAILED",
                message = "Could not load extension $packageName ($className).",
                throwable = error,
            )
            emptyList()
        }

        val status = if (sources.isEmpty()) ExtensionStatus.UNTRUSTED else ExtensionStatus.INSTALLED
        val pkg = ExtensionPackage(
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            libVersion = 1.6,
            sourceClassNames = listOf(className),
            status = status,
            signingKeyHashes = signers,
            sha256 = sha,
        )
        val ext = LoadedExtension(pkg, sources, file.absolutePath)
        loaded[packageName] = ext
        Diagnostics.info(
            category = DiagnosticCategory.STORAGE,
            component = "ExtensionRuntime",
            code = "EXTENSION_LOADED",
            message = "Loaded extension $packageName $versionName with ${sources.size} source(s).",
        )
        ext
    }

    @Suppress("UNCHECKED_CAST")
    private fun toLoadedSource(packageName: String, versionName: String, instance: Any): LoadedSource? {
        val type = instance.javaClass
        fun call(name: String): Any? = runCatching { type.getMethod(name).invoke(instance) }.getOrNull()
        val sourceId = call("getId")?.toString() ?: return null
        val name = call("getName") as? String ?: return null
        val categoryRaw = call("getCategory") as? String ?: return null
        val category = ContentCategory.fromName(categoryRaw) ?: return null
        val lang = call("getLang") as? String ?: ""
        val versionId = (call("getVersionId") as? Number)?.toInt() ?: 0
        val baseUrl = call("getBaseUrl") as? String ?: ""
        val entry = SourceEntry(
            id = "$packageName:$sourceId",
            name = name,
            categories = setOf(category),
            extensionPackageId = packageName,
            lang = lang,
            versionId = versionId,
            baseUrl = baseUrl,
            extensionVersion = versionName,
        )
        val methods = type.methods
            .filter { it.name in SUPPORTED_ACTIONS }
            .associateBy { it.name }
        return LoadedSource(entry, instance, methods)
    }

    /** Run one source action on the loaded extension instance. */
    fun query(sourceId: String, action: String, arg1: String, arg2: String): Result<String> = runCatching {
        val source = loadedSources().firstOrNull { it.entry.id == sourceId }
            ?: error("Source is not loaded. Install its extension first.")
        val method = source.methods[action]
            ?: error("Source does not support action '$action'.")
        val result: Any? = when (action) {
            "popular", "latest" -> method.invoke(source.instance, (arg1.toIntOrNull() ?: 1))
            "search" -> method.invoke(source.instance, arg1, (arg2.toIntOrNull() ?: 1))
            "details", "chapters", "pages", "streamUrl" -> method.invoke(source.instance, arg1)
            else -> error("Unsupported action '$action'.")
        }
        result as? String ?: ""
    }

    companion object {
        const val META_ENTRY_CLASS = "teamoroll.extension.CLASS"
        val SUPPORTED_ACTIONS = setOf("popular", "latest", "search", "details", "chapters", "pages", "streamUrl")
    }
}
