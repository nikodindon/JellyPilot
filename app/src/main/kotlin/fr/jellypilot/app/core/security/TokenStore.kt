package fr.jellypilot.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encrypts the Jellyfin access token with an AES-256-GCM key stored in the Android Keystore.
 * The ciphertext + IV are kept in a private SharedPreferences file. Passwords are never stored.
 */
@Singleton
class TokenStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun saveToken(
            token: String,
            key: String = KEY_TOKEN,
        ) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
            val payload =
                Base64.encodeToString(iv, Base64.NO_WRAP) + SEPARATOR +
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit { putString(key, payload) }
        }

        fun readToken(key: String = KEY_TOKEN): String? {
            val payload = prefs.getString(key, null) ?: return null
            return runCatching {
                val (ivPart, dataPart) = payload.split(SEPARATOR, limit = 2)
                val iv = Base64.decode(ivPart, Base64.NO_WRAP)
                val data = Base64.decode(dataPart, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
                String(cipher.doFinal(data), Charsets.UTF_8)
            }.getOrNull()
        }

        fun clear() {
            prefs.edit { remove(KEY_TOKEN) }
        }

        fun remove(key: String) {
            prefs.edit { remove(key) }
        }

        private fun secretKey(): SecretKey {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec
                    .Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .build(),
            )
            return generator.generateKey()
        }

        private companion object {
            const val ANDROID_KEYSTORE = "AndroidKeyStore"
            const val KEY_ALIAS = "jellypilot_access_token"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val KEY_SIZE_BITS = 256
            const val TAG_BITS = 128
            const val PREFS_NAME = "jellypilot_secure_tokens"
            const val KEY_TOKEN = "access_token"
            const val SEPARATOR = "."
        }
    }
