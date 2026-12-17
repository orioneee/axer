package io.github.orioneee.internal.storage.kv

import android.os.Build
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import io.github.orioneee.internal.domain.storage.StorageDetail
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PrivateKey
import java.text.DateFormat
import java.util.Date
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory

/**
 * The app's Android Keystore keys. Key material never leaves the Keystore, so this lists keys with
 * their properties; they can only be deleted.
 */
internal class AndroidKeystoreSource : KeyValueSource {
    override val id = "android-keystore"
    override val name = "Keys"
    override val kind = StorageKind.AndroidKeystore
    override val isEditable = false
    override val isDeletable = true
    override val isSecure = true
    override val isObservable = false
    override val note = "Keys can't be read, even by the app: these are their properties."

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override fun entries(): Flow<List<StorageEntry>> = polling(3_000) { read() }.flowOn(Dispatchers.IO)

    override suspend fun size(): Int = withContext(Dispatchers.IO) { keyStore().size() }

    override suspend fun set(key: String, type: StorageValueType, value: String) =
        throw StorageException("Keystore keys can't be edited")

    override suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        keyStore().deleteEntry(key)
    }

    private fun read(): List<StorageEntry> {
        val store = keyStore()
        return store.aliases().toList().sorted().map { alias -> describe(store, alias) }
    }

    private fun describe(store: KeyStore, alias: String): StorageEntry {
        val details = mutableListOf<StorageDetail>()
        fun add(name: String, value: Any?) {
            if (value != null && value.toString().isNotEmpty()) details += StorageDetail(name, value.toString())
        }
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        fun Date.text() = date.format(this)

        if (!store.isKeyEntry(alias)) {
            add("Entry", "Trusted certificate")
            store.getCreationDate(alias)?.let { add("Created", it.text()) }
            return StorageEntry(alias, StorageValueType.KEY, "Certificate", details = details)
        }
        val key = runCatching { store.getKey(alias, null) }.getOrNull()
        val info = runCatching { keyInfo(key) }.getOrNull()
        add("Algorithm", key?.algorithm)
        if (info != null) {
            add("Size", "${info.keySize} bits")
            add("Purposes", purposes(info.purposes))
            add("Block modes", info.blockModes.joinToString().ifEmpty { null })
            add("Paddings", (info.encryptionPaddings + info.signaturePaddings).joinToString().ifEmpty { null })
            add("Digests", info.digests.joinToString().ifEmpty { null })
            add("Stored in", storage(info))
            add("User authentication", if (info.isUserAuthenticationRequired) "Required" else "Not required")
            if (info.isUserAuthenticationRequired && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add("Invalidated by new biometrics", if (info.isInvalidatedByBiometricEnrollment) "Yes" else "No")
            }
            info.keyValidityStart?.let { add("Valid from", it.text()) }
            info.keyValidityForOriginationEnd?.let { add("Valid until", it.text()) }
        }
        store.getCreationDate(alias)?.let { add("Created", it.text()) }

        val summary = listOfNotNull(
            key?.algorithm,
            info?.keySize?.takeIf { it > 0 }?.toString(),
            info?.let { storage(it) },
            if (info?.isUserAuthenticationRequired == true) "auth required" else null,
        ).joinToString(" · ")
        return StorageEntry(alias, StorageValueType.KEY, summary.ifEmpty { "Key" }, details = details)
    }

    private fun keyInfo(key: java.security.Key?): KeyInfo? = when (key) {
        is SecretKey -> SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore")
            .getKeySpec(key, KeyInfo::class.java) as KeyInfo
        is PrivateKey -> KeyFactory.getInstance(key.algorithm, "AndroidKeyStore")
            .getKeySpec(key, KeyInfo::class.java)
        else -> null
    }

    @Suppress("DEPRECATION")
    private fun storage(info: KeyInfo): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when (info.securityLevel) {
                KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox"
                KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE"
                KeyProperties.SECURITY_LEVEL_SOFTWARE -> "Software"
                KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> "Secure hardware"
                else -> "Unknown"
            }
        } else if (info.isInsideSecureHardware) {
            "Secure hardware"
        } else {
            "Software"
        }

    private fun purposes(mask: Int): String = listOfNotNull(
        "encrypt".takeIf { mask and KeyProperties.PURPOSE_ENCRYPT != 0 },
        "decrypt".takeIf { mask and KeyProperties.PURPOSE_DECRYPT != 0 },
        "sign".takeIf { mask and KeyProperties.PURPOSE_SIGN != 0 },
        "verify".takeIf { mask and KeyProperties.PURPOSE_VERIFY != 0 },
        "wrap".takeIf { mask and 32 != 0 }, // PURPOSE_WRAP_KEY, API 28
        "agree".takeIf { mask and 64 != 0 }, // PURPOSE_AGREE_KEY, API 31
    ).joinToString()
}
