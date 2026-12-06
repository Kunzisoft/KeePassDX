/*
 * Copyright 2025 Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 *  KeePassDX is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  KeePassDX is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with KeePassDX.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package com.kunzisoft.keepass.credentialprovider.passkey.data

import android.util.Log
import androidx.credentials.exceptions.GetCredentialUnknownException
import com.kunzisoft.encrypt.Base64Helper.Companion.b64Encode
import com.kunzisoft.encrypt.Signature
import org.json.JSONObject

class AuthenticatorAssertionResponse(
    requestOptions: PublicKeyCredentialRequestOptions,
    private val userPresent: Boolean,
    private val userVerified: Boolean,
    private val backupEligibility: Boolean,
    private val backupState: Boolean,
    private var userHandle: String,
    privateKey: CharArray,
    private val clientDataResponse: ClientDataResponse,
    override val clientExtensionResults: AuthenticationExtensionsClientOutputs? = null
) : AuthenticatorExtensionResponse {

    override var clientJson = JSONObject()
    private var authenticatorData: ByteArray = run {
        val extensionAuthData = clientExtensionResults?.toAuthDataCbor(isRegistration = false)
        val authData = AuthenticatorData.buildAuthenticatorData(
            relyingPartyId = requestOptions.rpId.toByteArray(),
            userPresent = userPresent,
            userVerified = userVerified,
            backupEligibility = backupEligibility,
            backupState = backupState,
            extensionsPresent = extensionAuthData != null
        )
        if (extensionAuthData != null) {
            authData + Cbor().encode(extensionAuthData)
        } else {
            authData
        }
    }
    private var signature: ByteArray = byteArrayOf()

    init {
        try {
            // Wiped with the finally block, fix #2554
            val privateKeyCopy = privateKey.copyOf()
            signature = Signature.sign(privateKeyCopy, dataToSign())
        } catch (e: Exception) {
            Log.e(this::class.java.simpleName, "Unable to sign: ${e.message}")
            throw GetCredentialUnknownException("Signing failed")
        }
    }

    private fun dataToSign(): ByteArray {
        return authenticatorData + clientDataResponse.hashData()
    }

    override fun json(): JSONObject {
        // https://www.w3.org/TR/webauthn-3/#authdata-flags
        return clientJson.apply {
            put("clientDataJSON", clientDataResponse.buildResponse())
            put("authenticatorData", b64Encode(authenticatorData))
            put("signature", b64Encode(signature))
            put("userHandle", userHandle.ifEmpty { JSONObject.NULL })
        }
    }
}
