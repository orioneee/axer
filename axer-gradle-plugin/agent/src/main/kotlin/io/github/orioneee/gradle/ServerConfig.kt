package io.github.orioneee.gradle

import java.io.Serializable
import java.util.Base64

data class ServerConfig(
    val isEnabled: Boolean,
    val port: Int,
    val isReadOnly: Boolean,
    val sendInfoMessages: Boolean,
) : Serializable {
    fun values(): List<Any> = listOf(isEnabled, port, isReadOnly, sendInfoMessages)
}

data class ServersConfig(
    val accessToken: String,
    val server: ServerConfig,
    val mcp: ServerConfig,
) : Serializable {
    fun values(): List<Any> = listOf<Any>(accessToken) + server.values() + mcp.values()

    fun encode() = (listOf(Base64.getEncoder().encodeToString(accessToken.toByteArray())) + values().drop(1)).joinToString(",")

    companion object {
        fun decode(text: String): ServersConfig {
            val parts = text.split(',')
            fun server(at: Int) =
                ServerConfig(parts[at].toBoolean(), parts[at + 1].toInt(), parts[at + 2].toBoolean(), parts[at + 3].toBoolean())
            return ServersConfig(String(Base64.getDecoder().decode(parts[0])), server(1), server(5))
        }
    }
}
