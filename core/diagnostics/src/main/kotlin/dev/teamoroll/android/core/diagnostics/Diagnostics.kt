package dev.teamoroll.android.core.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Central, process-wide diagnostics logger.
 *
 * Normal logging only enqueues work to one background thread, so callers on the
 * main thread never wait for file access. Logging failures are swallowed by
 * design: diagnostics must never crash the app.
 */
object Diagnostics {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "teamo-diagnostics").apply { isDaemon = true }
    }
    private val _entries = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticEntry>> = _entries.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var store: DiagnosticLogStore? = null

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        runCatching {
            appContext = context.applicationContext
            val target = File(context.filesDir, "diagnostics/diagnostics.log")
            val created = DiagnosticLogStore(
                file = target,
                maxEntries = DiagnosticLogStore.DEFAULT_MAX_ENTRIES,
                maxBytes = DiagnosticLogStore.DEFAULT_MAX_BYTES,
            )
            store = created
            executor.execute {
                runCatching { _entries.value = created.load() }
            }
        }
    }

    fun log(
        severity: DiagnosticSeverity,
        category: DiagnosticCategory,
        component: String,
        code: String,
        message: String,
        throwable: Throwable? = null,
        waitMs: Long = 0L,
    ) {
        runCatching {
            val entry = DiagnosticEntry(
                timestamp = System.currentTimeMillis(),
                severity = severity,
                category = category,
                component = component,
                code = code,
                message = DiagnosticSanitizer.sanitize(message).ifBlank { "No details" },
                exceptionType = throwable?.let { DiagnosticSanitizer.sanitize(it.javaClass.name) },
                stackTrace = DiagnosticSanitizer.sanitizeStackTrace(throwable?.stackTraceToString()),
            )
            val task = Runnable {
                runCatching {
                    val target = store ?: return@runCatching
                    target.append(listOf(entry))
                    _entries.value = target.load()
                }
            }
            if (waitMs > 0L) {
                val latch = CountDownLatch(1)
                executor.execute {
                    try {
                        task.run()
                    } finally {
                        latch.countDown()
                    }
                }
                latch.await(waitMs, TimeUnit.MILLISECONDS)
            } else {
                executor.execute(task)
            }
        }
    }

    fun error(
        category: DiagnosticCategory,
        component: String,
        code: String,
        message: String,
        throwable: Throwable? = null,
        waitMs: Long = 0L,
    ) = log(DiagnosticSeverity.ERROR, category, component, code, message, throwable, waitMs)

    fun warn(
        category: DiagnosticCategory,
        component: String,
        code: String,
        message: String,
        throwable: Throwable? = null,
    ) = log(DiagnosticSeverity.WARN, category, component, code, message, throwable)

    fun info(category: DiagnosticCategory, component: String, code: String, message: String) =
        log(DiagnosticSeverity.INFO, category, component, code, message)

    fun clear() {
        executor.execute {
            runCatching {
                store?.clear()
                _entries.value = emptyList()
            }
        }
    }

    fun deviceInfo(): DiagnosticDeviceInfo {
        val context = appContext ?: return DiagnosticDeviceInfo()
        return runCatching {
            val packageManager = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(context.packageName, 0)
            }
            val versionCode = if (Build.VERSION.SDK_INT >= 28) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            val appName = runCatching {
                info.applicationInfo?.let { applicationInfo ->
                    packageManager.getApplicationLabel(applicationInfo).toString()
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "TeAmoRoll"
            DiagnosticDeviceInfo(
                appName = appName,
                versionName = info.versionName ?: "Unknown",
                versionCode = versionCode,
                androidRelease = Build.VERSION.RELEASE ?: "Unknown",
                sdkInt = Build.VERSION.SDK_INT,
                manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "Unknown",
                model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Unknown",
            )
        }.getOrDefault(DiagnosticDeviceInfo())
    }

    fun installUncaughtExceptionHandler() {
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            if (previous is CrashHandler) return
            Thread.setDefaultUncaughtExceptionHandler(CrashHandler(previous))
        }
    }

    private class CrashHandler(
        private val previous: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            error(
                category = DiagnosticCategory.APPLICATION,
                component = "Application",
                code = "APP_CRASH",
                message = "Uncaught exception on thread ${thread.name}",
                throwable = throwable,
                waitMs = CRASH_FLUSH_MS,
            )
            previous?.uncaughtException(thread, throwable)
        }
    }

    private const val CRASH_FLUSH_MS = 400L
}
