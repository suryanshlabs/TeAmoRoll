package dev.teamoroll.android.data.extension

import dalvik.system.PathClassLoader

/**
 * Path class loader that tries the extension APK first.
 *
 * Extension classes must win over app classes with the same name so a loaded
 * source uses its own bundled API, while shared app classes still resolve from
 * the parent when the extension does not ship them.
 */
class ChildFirstPathClassLoader(
    dexPath: String,
    parent: ClassLoader,
) : PathClassLoader(dexPath, parent) {

    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        // The platform boot classpath is always resolved by the parent.
        if (name.startsWith("java.") || name.startsWith("android.") || name.startsWith("javax.")) {
            return super.loadClass(name, resolve)
        }
        val loaded = findLoadedClass(name)
        if (loaded != null) return loaded
        return try {
            val fromChild = findClass(name)
            if (resolve) resolveClass(fromChild)
            fromChild
        } catch (_: ClassNotFoundException) {
            super.loadClass(name, resolve)
        }
    }
}
