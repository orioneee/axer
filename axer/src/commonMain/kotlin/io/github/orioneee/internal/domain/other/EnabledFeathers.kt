package io.github.orioneee.internal.domain.other

import kotlinx.serialization.Serializable

@Serializable
data class EnabledFeathers(
    val isEnabledRequests: Boolean,
    val isEnabledExceptions: Boolean,
    val isEnabledLogs: Boolean,
    val isEnabledDatabase: Boolean,
    val isReadOnly: Boolean,
    // Absent from older servers, which have no Storage tab.
    val isEnabledStorage: Boolean = false,
    // Absent from older servers, which can't change the app's traffic.
    val isMockingSupported: Boolean = false,
){
    companion object {
        val Default = EnabledFeathers(
            isEnabledRequests = true,
            isEnabledExceptions = true,
            isEnabledLogs = true,
            isEnabledDatabase = true,
            isReadOnly = false,
            isEnabledStorage = true,
        )
    }
}