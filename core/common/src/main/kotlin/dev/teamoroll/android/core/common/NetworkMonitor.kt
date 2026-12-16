package dev.teamoroll.android.core.common

import kotlinx.coroutines.flow.Flow

/** Connectivity state used for downloads and friendly error messages. */
interface NetworkMonitor {
    val isOnline: Flow<Boolean>
    fun isWifiConnected(): Boolean
}
