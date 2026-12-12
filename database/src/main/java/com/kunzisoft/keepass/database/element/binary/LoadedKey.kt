package com.kunzisoft.keepass.database.element.binary

import com.kunzisoft.encrypt.HashManager
import java.io.Serializable
import java.security.Key
import javax.crypto.spec.SecretKeySpec

/**
 * Key loaded in memory for binary encryption and decryption.
 */
class LoadedKey(val key: Key, val iv: ByteArray): Serializable {
    companion object {
        const val BINARY_CIPHER = "Blowfish/CBC/PKCS5Padding"

        /**
         * Generates a new cipher key and IV for binary encryption.
         */
        fun generateNewCipherKey(): LoadedKey {
            return LoadedKey(
                SecretKeySpec(HashManager.generateRandom(16), "Blowfish"),
                HashManager.generateRandom(8)
            )
        }
    }
}