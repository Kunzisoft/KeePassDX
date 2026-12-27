package com.kunzisoft.keepass.otp

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OtpEntryFieldsTest {

    private val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Test
    fun testSteamAuthorityUriUsesSteamTokens() {
        val uri = "otpauth://steam/Steam%3Abob?period=30&digits=5&algorithm=SHA1&secret=$secret&issuer=Steam"
        val otpElement = OtpEntryFields.parseOTPUri(uri)!!
        assertEquals(OtpType.TOTP, otpElement.type)
        assertEquals(OtpTokenType.STEAM, otpElement.tokenType)
        assertEquals(5, otpElement.digits)
        assertEquals(30, otpElement.period)
        assertEquals("Steam", otpElement.issuer)
        assertEquals("bob", otpElement.name)
    }

    @Test
    fun testSteamAuthorityUriDefaultDigitsAndPeriod() {
        val uri = "otpauth://steam/Steam:bob?secret=$secret"
        val otpElement = OtpEntryFields.parseOTPUri(uri)!!
        assertEquals(OtpType.TOTP, otpElement.type)
        assertEquals(OtpTokenType.STEAM, otpElement.tokenType)
        assertEquals(TokenCalculator.STEAM_DEFAULT_DIGITS, otpElement.digits)
        assertEquals(TokenCalculator.TOTP_DEFAULT_PERIOD, otpElement.period)
    }

    @Test
    fun testTotpAuthorityWithEncoderParamStillUsesSteamTokens() {
        val uri = "otpauth://totp/Steam%3Abob?secret=$secret&encoder=steam"
        val otpElement = OtpEntryFields.parseOTPUri(uri)!!
        assertEquals(OtpTokenType.STEAM, otpElement.tokenType)
    }

    @Test
    fun testTotpAuthorityUriStaysRfc6238() {
        val uri = "otpauth://totp/Example%3Aalice?secret=$secret&issuer=Example"
        val otpElement = OtpEntryFields.parseOTPUri(uri)!!
        assertEquals(OtpType.TOTP, otpElement.type)
        assertEquals(OtpTokenType.RFC6238, otpElement.tokenType)
        assertEquals(TokenCalculator.OTP_DEFAULT_DIGITS, otpElement.digits)
    }
}
