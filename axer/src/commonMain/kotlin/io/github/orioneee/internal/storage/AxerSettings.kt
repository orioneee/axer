package io.github.orioneee.internal.storage

import com.russhwolf.settings.ObservableSettings
import io.github.orioneee.AxerConfig
import io.github.orioneee.internal.domain.other.Theme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

object AxerSettings {
    // Nothing is read or created while the class initializes: a failure here would
    // turn into ExceptionInInitializerError / NoClassDefFoundError for the process.
    private val settings = lazy { createSettings("AxerSettings") }

    internal val enableRequestMonitor = BooleanSettingItem(settings, "enableRequestMonitor")
    internal val enableExceptionMonitor = BooleanSettingItem(settings, "enableExceptionMonitor")
    internal val enableLogMonitor = BooleanSettingItem(settings, "enableLogMonitor")
    internal val enableDatabaseMonitor = BooleanSettingItem(settings, "enableDatabaseMonitor")
    internal val enableStorageMonitor = BooleanSettingItem(settings, "enableStorageMonitor")
    internal val enableSecureStorageMonitor = BooleanSettingItem(settings, "enableSecureStorageMonitor", false)
    internal val isRecordingLogs = BooleanSettingItem(settings, "isRecordingLogs")
    internal val isSendNotification = BooleanSettingItem(settings, "isSendNotification", true)
    internal val showMapRequests = BooleanSettingItem(settings, "showMapRequests", false)
    internal val toggledModules = StringSettingItem(settings, "toggledModules")

    /** Empty: the servers let anyone in. */
    internal val accessToken = StringSettingItem(settings, "accessToken")
    internal val pluginAccessToken = StringSettingItem(settings, "pluginAccessToken")

    val theme: SettingItem<Theme> = EnumSettingsItem(
        settings,
        "theme",
        Theme.FOLLOW_SYSTEM,
        Theme.serializer()
    )
    val themeFlow: StateFlow<Theme> by lazy {
        theme
            .asFlow()
            .stateIn(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
                started = SharingStarted.Eagerly,
                initialValue = theme.get()
            )
    }

    internal fun snapshotInto(config: AxerConfig) {
        config.enableRequestMonitor = enableRequestMonitor.get()
        config.enableExceptionMonitor = enableExceptionMonitor.get()
        config.enableLogMonitor = enableLogMonitor.get()
        config.enableDatabaseMonitor = enableDatabaseMonitor.get()
        config.enableStorageMonitor = enableStorageMonitor.get()
        config.enableSecureStorageMonitor = enableSecureStorageMonitor.get()
        config.isRecordingLogs = isRecordingLogs.get()
        config.isSendNotification = isSendNotification.get()
        config.accessToken = accessToken.get().ifEmpty { null }
    }

    internal fun configure(config: AxerConfig) {
        enableRequestMonitor.set(config.enableRequestMonitor)
        enableExceptionMonitor.set(config.enableExceptionMonitor)
        enableLogMonitor.set(config.enableLogMonitor)
        enableDatabaseMonitor.set(config.enableDatabaseMonitor)
        enableStorageMonitor.set(config.enableStorageMonitor)
        enableSecureStorageMonitor.set(config.enableSecureStorageMonitor)
        isRecordingLogs.set(config.isRecordingLogs)
        isSendNotification.set(config.isSendNotification)
        accessToken.set(config.accessToken.orEmpty().trim())
    }
}


internal expect fun createSettings(name: String): ObservableSettings