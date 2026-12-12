package com.kunzisoft.keepass.biometric

import android.os.Build
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import java.security.spec.AlgorithmParameterSpec
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec

/**
 * Cipher algorithm parameters used for biometric and device credential unlock.
 */
@RequiresApi(api = Build.VERSION_CODES.M)
enum class DeviceUnlockCipherAlgorithm(
    val keyAlias: String,
    val algorithm: String,
    val blockMode: String,
    val encryptionPadding: String,
    val transformation: String,
    val ivSizeBytes: Int,
    val isLegacy: Boolean = false
) {
    AES_CBC_PKCS7(
        keyAlias = "com.kunzisoft.keepass.biometric.key",
        algorithm = KeyProperties.KEY_ALGORITHM_AES,
        blockMode = KeyProperties.BLOCK_MODE_CBC,
        encryptionPadding = KeyProperties.ENCRYPTION_PADDING_PKCS7,
        transformation = "AES/CBC/PKCS7Padding",
        ivSizeBytes = 16,
        isLegacy = true
    ),
    AES_GCM_NO_PADDING(
        keyAlias = "com.kunzisoft.keepass.biometric.gcm.key",
        algorithm = KeyProperties.KEY_ALGORITHM_AES,
        blockMode = KeyProperties.BLOCK_MODE_GCM,
        encryptionPadding = KeyProperties.ENCRYPTION_PADDING_NONE,
        transformation = "AES/GCM/NoPadding",
        ivSizeBytes = 12,
        isLegacy = false
    );

    fun buildParameterSpec(ivSpecValue: ByteArray): AlgorithmParameterSpec {
        return when (this) {
            AES_CBC_PKCS7 -> IvParameterSpec(ivSpecValue)
            AES_GCM_NO_PADDING -> GCMParameterSpec(128, ivSpecValue)
        }
    }

    companion object {
        fun fromIvSpecValue(ivSpecValue: ByteArray): DeviceUnlockCipherAlgorithm {
            return if (ivSpecValue.size == AES_CBC_PKCS7.ivSizeBytes) {
                AES_CBC_PKCS7
            } else {
                AES_GCM_NO_PADDING
            }
        }
    }
}