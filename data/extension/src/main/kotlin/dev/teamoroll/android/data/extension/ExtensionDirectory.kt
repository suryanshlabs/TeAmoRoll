package dev.teamoroll.android.data.extension

import android.content.Context
import java.io.File

/**
 * APK file helper shared by store install and install-from-file.
 *
 * Android refuses to load a writable dex file. Every APK is written while the
 * folder is temporarily writable, then the file is set read-only and the folder
 * keeps only read/execute permission. Updates first make the old file writable
 * and delete it, then copy the new one and lock it again.
 */
class ExtensionApkStore(private val context: Context) {

    fun extensionDir(): File = File(context.filesDir, "extensions").apply { mkdirs() }

    fun apkFile(packageName: String): File = File(extensionDir(), "$packageName.apk")

    fun dexCacheDir(): File = File(context.cacheDir, "extensions").apply { mkdirs() }

    fun readOnlyApk(packageName: String): File = apkFile(packageName).also { file ->
        if (file.exists() && file.canWrite()) file.setReadOnly()
    }

    fun install(packageName: String, bytes: ByteArray): File {
        val dir = extensionDir()
        val file = apkFile(packageName)
        withWritableDir(dir) {
            val temp = File(dir, "$packageName.tmp")
            deleteWritable(temp)
            deleteWritable(file)
            temp.writeBytes(bytes)
            if (!temp.renameTo(file)) {
                file.writeBytes(bytes)
                deleteWritable(temp)
            }
            file.setReadOnly()
        }
        return file
    }

    fun delete(packageName: String) {
        val dir = extensionDir()
        withWritableDir(dir) {
            deleteWritable(apkFile(packageName))
            deleteWritable(File(dir, "$packageName.tmp"))
        }
    }

    fun lockDir() {
        val dir = extensionDir()
        dir.setReadable(true, false)
        dir.setExecutable(true, false)
        dir.setWritable(false, false)
    }

    private fun withWritableDir(dir: File, block: () -> Unit) {
        dir.mkdirs()
        dir.setWritable(true, false)
        dir.setReadable(true, false)
        dir.setExecutable(true, false)
        try {
            block()
        } finally {
            lockDir()
        }
    }

    private fun deleteWritable(file: File) {
        if (!file.exists()) return
        file.setWritable(true)
        if (!file.delete()) file.deleteOnExit()
    }
}
