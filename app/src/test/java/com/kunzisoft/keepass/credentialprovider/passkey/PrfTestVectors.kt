package com.kunzisoft.keepass.credentialprovider.passkey

import com.kunzisoft.encrypt.HashManager
import com.kunzisoft.keepass.credentialprovider.passkey.data.AuthenticationExtensionsClientInputs.Companion.getAuthenticationExtensionsClientInputs
import com.kunzisoft.keepass.credentialprovider.passkey.data.AuthenticationExtensionsClientOutputs
import com.kunzisoft.keepass.credentialprovider.passkey.data.AuthenticationExtensionsPRFInputs.Companion.getAuthenticationExtensionsPRFInputs
import com.kunzisoft.keepass.credentialprovider.passkey.data.AuthenticationExtensionsPRFOutputs
import com.kunzisoft.keepass.credentialprovider.passkey.data.AuthenticationExtensionsPRFValues
import com.kunzisoft.keepass.credentialprovider.passkey.data.AuthenticationExtensionsPRFValues.Companion.getAuthenticationExtensionsPRFValues
import com.kunzisoft.keepass.credentialprovider.passkey.util.PasskeyHelper
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrfTestVectors {

    private fun hex(value: String) =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // Test-vectors CTAP2 hmac-secret extension
    // https://www.w3.org/TR/webauthn-3/#test-vectors-extensions-prf-ctap
    @Test
    fun derivesSaltForSingleInput() {
        val first = hex("576562417574686e20505246207465737420766563746f727302")

        assertArrayEquals(
            hex("527413ebb48293772df30f031c5ac4650c7de14bf9498671ae163447b6a772b3"),
            PasskeyHelper.derivePrfSalt(first),
        )
    }

    @Test
    fun derivesSaltForSecondInput() {
        val second = hex("576562417574686e20505246207465737420766563746f727303")

        assertArrayEquals(
            hex("d68ac03329a10ee5e0ec834492bb9a96a0e547baf563bf78ccbe8789b22e776b"),
            PasskeyHelper.derivePrfSalt(second),
        )
    }

    @Test
    fun evaluatesSingleInputAgainstSpecVector() {
        val secret = hex("437e065e723a98b2f08f39d8baf7c53ecb3c363c5e5104bdaaf5d5ca2e028154")
        val first = hex("576562417574686e20505246207465737420766563746f727302")

        val resultFirst = PasskeyHelper.computePrfValue(secret, first)

        assertArrayEquals(
            hex("3c33e07d202c3b029cc21f1722767021bf27d595933b3d2b6a1b9d5dddc77fae"),
            resultFirst,
        )
    }

    @Test
    fun evaluatesTwoInputsAgainstSpecVectors() {
        val secret = hex("437e065e723a98b2f08f39d8baf7c53ecb3c363c5e5104bdaaf5d5ca2e028154")
        val first = hex("576562417574686e20505246207465737420766563746f727302")
        val second = hex("576562417574686e20505246207465737420766563746f727303")

        val resultFirst = PasskeyHelper.computePrfValue(secret, first)
        val resultSecond = PasskeyHelper.computePrfValue(secret, second)

        assertArrayEquals(
            hex("3c33e07d202c3b029cc21f1722767021bf27d595933b3d2b6a1b9d5dddc77fae"),
            resultFirst,
        )
        assertArrayEquals(
            hex("a62a8773b19cda90d7ed4ef72a80a804320dbd3997e2f663805ad1fd3293d50b"),
            resultSecond,
        )
    }

    @Test
    fun parsesPrfAlreadyHashedAndPrefersStandardPrf() {
        val extensions = JSONObject().put("prfAlreadyHashed", JSONObject())
        val request = JSONObject().put("extensions", extensions)
        fun inputs() = request.getAuthenticationExtensionsClientInputs("extensions").prf

        assertEquals(true, inputs()?.prfAlreadyHashed)
        extensions.put("prf", JSONObject())
        assertEquals(false, inputs()?.prfAlreadyHashed)
        extensions.remove("prf")
        extensions.remove("prfAlreadyHashed")
        assertNull(inputs())
    }

    @Test
    fun evaluatesPrfAlreadyHashedSaltsAgainstSpecVectors() {
        val secret = hex("437e065e723a98b2f08f39d8baf7c53ecb3c363c5e5104bdaaf5d5ca2e028154")
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val values = JSONObject()
            .put("first", encoder.encodeToString(hex("527413ebb48293772df30f031c5ac4650c7de14bf9498671ae163447b6a772b3")))
            .put("second", encoder.encodeToString(hex("d68ac03329a10ee5e0ec834492bb9a96a0e547baf563bf78ccbe8789b22e776b")))
        val payloads = listOf(
            JSONObject().put("eval", values),
            JSONObject().put("evalByCredential", JSONObject().put("id", values))
        )
        for (payload in payloads) {
            val request = JSONObject().put("extensions", JSONObject().put("prfAlreadyHashed", payload))
            val inputs = request.getAuthenticationExtensionsClientInputs("extensions").prf
            assertNotNull(inputs)
            assertEquals(true, inputs!!.prfAlreadyHashed)
            val eval = inputs.evalByCredential?.get("id") ?: inputs.eval
            assertNotNull(eval)
            assertArrayEquals(
                hex("3c33e07d202c3b029cc21f1722767021bf27d595933b3d2b6a1b9d5dddc77fae"),
                PasskeyHelper.computePrfValue(secret, eval!!.first, inputs.prfAlreadyHashed),
            )
            assertArrayEquals(
                hex("a62a8773b19cda90d7ed4ef72a80a804320dbd3997e2f663805ad1fd3293d50b"),
                PasskeyHelper.computePrfValue(secret, eval.second!!, inputs.prfAlreadyHashed),
            )
        }
    }

    @Test
    fun testCredentialIdDerivation() {
        // From Section 16.17.1.1: Base64Url(SHA-256(IKM || 0x00))"
        val expectedCredentialId = "e02eZ9lPp0UdkF4vGRO4-NxlhWBkL1FCmsmb1tTfRyE"
        val expectedHash = Base64.getUrlDecoder().decode(expectedCredentialId)

        val ikm = "WebAuthn PRF test vectors".toByteArray(Charsets.UTF_8)
        val actualHash = HashManager.sha256(ikm, byteArrayOf(0x00))

        assertArrayEquals("Credential ID hash must match WebAuthn spec derivation", expectedHash, actualHash)
    }

    @Test
    fun testRegistrationPrfOutput() {
        // From Section 16.17.1.1: SHA-256(IKM || 0x01)
        val expectedRegistrationResult = hex("c4172e982e9097c39a6c0cb720cb375b92e3fcad154a63e43a93f1096b1e1973")

        val ikm = "WebAuthn PRF test vectors".toByteArray(Charsets.UTF_8)
        val actualResult = HashManager.sha256(ikm, byteArrayOf(0x01))

        assertArrayEquals("Registration PRF output should match SHA-256(IKM || 0x01)", expectedRegistrationResult, actualResult)
    }

    @Test
    fun testCleartextPrf() {
        val prfValues = AuthenticationExtensionsPRFValues(
            first = hex("f54746b8cf04bf43e873c262d4bc213d53879a6db62f7eae8dd691a3f7ba3026")
        )
        val prfOutputs = AuthenticationExtensionsPRFOutputs(results = prfValues)
        val clientOutputs = AuthenticationExtensionsClientOutputs(prf = prfOutputs)

        // For assertion (isRegistration = false): authData CBOR MUST NOT contain PRF results
        val authDataCborAssertion = clientOutputs.toAuthDataCbor(isRegistration = false)
        assertNull("Authenticator extension outputs MUST NOT contain cleartext PRF outputs during assertion", authDataCborAssertion)

        // For registration (isRegistration = true): authData CBOR MUST NOT contain PRF extension block
        val authDataCborRegistration = clientOutputs.toAuthDataCbor(isRegistration = true)
        assertNull("Registration authData CBOR MUST NOT contain PRF extension block", authDataCborRegistration)
    }

    @Test
    fun testPrfNullEval() {
        val jsonString = """{"eval": null}"""
        val jsonObject = JSONObject(jsonString)
        val prfInputs = jsonObject.getAuthenticationExtensionsPRFInputs()
        assertNull(prfInputs.eval)
    }

    @Test
    fun testPrfNullSecond() {
        val firstB64Url = "V2ViQXV0aG4gUFJG"
        val jsonString = """{"first": "$firstB64Url", "second": null}"""
        val jsonObject = JSONObject(jsonString)
        val prfValues = jsonObject.getAuthenticationExtensionsPRFValues()
        assertNotNull(prfValues.first)
        assertNull(prfValues.second)
    }

    @Test
    fun testPrfAlreadyHashed() {
        val secret = hex("437e065e723a98b2f08f39d8baf7c53ecb3c363c5e5104bdaaf5d5ca2e028154")
        val preDerivedSalt = hex("527413ebb48293772df30f031c5ac4650c7de14bf9498671ae163447b6a772b3")

        val resultWithAlreadyHashed = PasskeyHelper.computePrfValue(secret, preDerivedSalt, saltAlreadyHashed = true)

        assertArrayEquals(
            hex("3c33e07d202c3b029cc21f1722767021bf27d595933b3d2b6a1b9d5dddc77fae"),
            resultWithAlreadyHashed
        )
    }
}
