package io.github.orioneee.gradle

import org.gradle.api.Action
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Nested

abstract class AxerExtension {
    abstract val buildTypes: SetProperty<String>
    abstract val okHttp: Property<Boolean>
    abstract val ktor: Property<Boolean>
    abstract val cronet: Property<Boolean>
    abstract val errorHandler: Property<Boolean>
    abstract val room: Property<Boolean>
    abstract val preferences: Property<Boolean>
    abstract val encryptedPreferences: Property<Boolean>
    abstract val dataStore: Property<Boolean>
    abstract val accessToken: Property<String>

    @get:Nested
    abstract val server: AxerServerOptions

    @get:Nested
    abstract val mcp: AxerServerOptions

    fun server(action: Action<AxerServerOptions>) = action.execute(server)

    fun mcp(action: Action<AxerServerOptions>) = action.execute(mcp)
}

abstract class AxerServerOptions {
    abstract val enabled: Property<Boolean>
    abstract val port: Property<Int>
    abstract val readOnly: Property<Boolean>
    abstract val sendInfoMessages: Property<Boolean>
}
