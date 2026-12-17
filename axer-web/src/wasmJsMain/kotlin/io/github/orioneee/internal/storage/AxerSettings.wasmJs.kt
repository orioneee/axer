package io.github.orioneee.internal.storage

import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ObservableSettings
import com.russhwolf.settings.StorageSettings
import com.russhwolf.settings.observable.makeObservable

@OptIn(ExperimentalSettingsApi::class)
internal actual fun createSettings(name: String): ObservableSettings =
    StorageSettings().makeObservable()
