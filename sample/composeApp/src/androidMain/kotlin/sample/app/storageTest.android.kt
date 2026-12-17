package sample.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.ECGenParameterSpec
import javax.crypto.KeyGenerator
import kotlin.random.Random

private val context: Context get() = KoinPlatform.getKoin().get()

private val prefs get() = context.getSharedPreferences("sample_prefs", Context.MODE_PRIVATE)

internal actual fun dataStorePath(fileName: String): String =
    context.filesDir.resolve("datastore").apply { mkdirs() }.resolve(fileName).absolutePath

internal actual val platformStorageTitle = "SharedPreferences & Keystore"

// SharedPreferences are found by Axer without registration.
internal actual fun registerPlatformStores() = Unit

internal actual fun platformStorageActions(): List<StorageAction> = listOf(
    StorageAction("Prefs: all types") {
        prefs.edit {
            putString("user_name", randomName())
            putInt("launch_count", prefs.getInt("launch_count", 0) + 1)
            putLong("last_opened", nowMs())
            putFloat("volume", Random.nextFloat())
            putBoolean("notifications", Random.nextBoolean())
            putStringSet("tags", randomTags())
        }
    },
    StorageAction("Prefs: toggle") {
        prefs.edit { putBoolean("notifications", !prefs.getBoolean("notifications", false)) }
    },
    StorageAction("Prefs: burst 50") {
        withContext(Dispatchers.IO) {
            repeat(50) { prefs.edit(commit = true) { putInt("counter", prefs.getInt("counter", 0) + 1) } }
        }
    },
    StorageAction("Prefs: remove") {
        prefs.edit { remove("user_name") }
    },
    StorageAction("New prefs file") {
        // Axer finds new files within a few seconds.
        context.getSharedPreferences("feature_flags_${Random.nextInt(100)}", Context.MODE_PRIVATE).edit {
            putBoolean("new_checkout", Random.nextBoolean())
            putString("variant", listOf("A", "B", "C").random())
        }
    },
    StorageAction("Keystore: AES key") {
        withContext(Dispatchers.IO) {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(
                    KeyGenParameterSpec.Builder(
                        "sample_aes_${Random.nextInt(1000)}",
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
            }.generateKey()
        }
    },
    StorageAction("Keystore: EC key") {
        withContext(Dispatchers.IO) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(
                    KeyGenParameterSpec.Builder("sample_ec_${Random.nextInt(1000)}", KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .build()
                )
            }.generateKeyPair()
        }
    },
    StorageAction("Keystore: delete") {
        withContext(Dispatchers.IO) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            store.aliases().toList().filter { it.startsWith("sample_") }.forEach(store::deleteEntry)
        }
    },
)
