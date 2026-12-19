package io.github.orioneee.internal.mock

import io.github.orioneee.internal.domain.mock.INVALID_DELAY
import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.MockSettings
import io.github.orioneee.internal.domain.mock.problem
import io.github.orioneee.internal.utils.AxerLock
import io.github.orioneee.internal.utils.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.Json

/** A directory of Axer's own that survives restarts and is not backed up. */
internal expect fun mockDirectory(): String

/**
 * The mock rules of this app, in a JSON file of their own: Axer's database is dropped whenever its
 * schema changes, and Java preferences can't hold a response body. Read on first use, so the rules
 * already apply to the first request of a launch.
 */
internal object MockStore {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }
    private val lock = AxerLock()
    private val state by lazy { MutableStateFlow(read()) }
    val config: StateFlow<MockConfig> get() = state.asStateFlow()

    /**
     * Replaces the rule with the same id, or adds a new one on top. A rule that is on turns mocking
     * back on: one that silently does nothing looks broken.
     */
    fun save(rule: MockRule) {
        rule.problem()?.let { throw MockException(it) }
        update { config ->
            val isKnown = config.rules.any { it.id == rule.id }
            config.copy(
                settings = config.settings.copy(isEnabled = config.settings.isEnabled || rule.isEnabled),
                rules = if (isKnown) config.rules.map { if (it.id == rule.id) rule else it } else listOf(rule) + config.rules,
            )
        }
    }

    fun delete(id: String) = update { config -> config.copy(rules = config.rules.filter { it.id != id }) }

    fun save(settings: MockSettings) {
        val delay = settings.delay
        if (delay != null && delay.minMs !in 0..delay.maxMs) {
            throw MockException(INVALID_DELAY)
        }
        update { it.copy(settings = settings) }
    }

    private fun update(change: (MockConfig) -> MockConfig) = lock.withLock {
        val next = change(state.value)
        if (next != state.value) {
            write(next)
            state.value = next
        }
    }

    private fun file() = Path(mockDirectory(), "axer_mocks.json")

    private fun read(): MockConfig = try {
        val file = file()
        if (!SystemFileSystem.exists(file)) {
            MockConfig()
        } else {
            val text = SystemFileSystem.source(file).buffered().use { it.readString() }
            json.decodeFromString<MockConfig>(text).also {
                // Rules outlive the launch they were made in: say so where the developer looks.
                if (it.isActive) println("Axer: mocking is on (rules: ${it.enabledRules.size}, delay for all requests: ${it.settings.delay ?: "none"})")
            }
        }
    } catch (e: Throwable) {
        println("Axer: failed to read mock rules: $e")
        MockConfig()
    }

    private fun write(config: MockConfig) {
        val text = json.encodeToString(MockConfig.serializer(), config)
        val file = file()
        val temporary = Path(mockDirectory(), "axer_mocks.json.tmp")
        fun writeTo(path: Path) = SystemFileSystem.sink(path).buffered().use { it.writeString(text) }
        writeTo(temporary)
        try {
            SystemFileSystem.atomicMove(temporary, file)
        } catch (_: UnsupportedOperationException) {
            // Android 7 has no java.nio.file.
            writeTo(file)
            SystemFileSystem.delete(temporary)
        }
    }
}
