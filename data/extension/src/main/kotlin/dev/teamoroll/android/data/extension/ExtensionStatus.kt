package dev.teamoroll.android.data.extension

/** Extension status enumeration following Mihon conventions. */
enum class ExtensionStatus(val label: String) {
    AVAILABLE("Available"),
    INSTALLED("Installed"),
    UNTRUSTED("Untrusted"),
    DISABLED("Disabled"),
    ERROR("Error");

    override fun toString(): String = label
}
