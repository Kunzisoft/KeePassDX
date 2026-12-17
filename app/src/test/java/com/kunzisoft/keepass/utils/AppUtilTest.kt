package com.kunzisoft.keepass.utils

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import androidx.test.core.app.ApplicationProvider
import com.kunzisoft.keepass.credentialprovider.passkey.data.AndroidPrivilegedApp
import com.kunzisoft.keepass.database.crypto.kdf.Limits
import com.kunzisoft.keepass.database.element.binary.BinaryData.Companion.MAX_BINARY_BYTE
import com.kunzisoft.keepass.utils.AppUtil.getKdfLimits
import com.kunzisoft.keepass.utils.AppUtil.getLimits
import com.kunzisoft.keepass.utils.AppUtil.getSafeMemoryLimit
import com.kunzisoft.keepass.utils.AppUtil.getSafeParallelismLimit
import com.kunzisoft.keepass.utils.AppUtil.isMemorySufficient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUtilTest {

    private lateinit var context: Context
    private lateinit var activityManager: ActivityManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    }

    @Test
    fun testGetSafeMemoryLimit() {
        val memoryInfo = ActivityManager.MemoryInfo()
        memoryInfo.availMem = 1000L
        shadowOf(activityManager).setMemoryInfo(memoryInfo)

        // Ratio 1.0
        assertEquals(1000uL, context.getSafeMemoryLimit(maxRatio = 1.0f))

        // Ratio 0.5
        assertEquals(500uL, context.getSafeMemoryLimit(maxRatio = 0.5f))

        // With maxMemory lower than ratio
        assertEquals(300uL, context.getSafeMemoryLimit(maxMemory = 300u, maxRatio = 0.5f))

        // With maxMemory higher than ratio
        assertEquals(500uL, context.getSafeMemoryLimit(maxMemory = 700u, maxRatio = 0.5f))
    }

    @Test
    fun testGetSafeMemoryLimitWithType() {
        val memoryInfo = ActivityManager.MemoryInfo()
        memoryInfo.availMem = 1000L
        shadowOf(activityManager).setMemoryInfo(memoryInfo)

        // KDF type: maxMemory = Long.MAX_VALUE, ratio = 0.75f
        assertEquals(750uL, context.getSafeMemoryLimit(Limits.LimitOperationType.KDF))

        // BINARY type: maxMemory = MAX_BINARY_BYTE, ratio = 0.2f (1/5)
        // 1000 * 0.2 = 200
        assertEquals(200uL, context.getSafeMemoryLimit(Limits.LimitOperationType.BINARY))
        
        // Test with availMem large enough to hit MAX_BINARY_BYTE
        memoryInfo.availMem = (MAX_BINARY_BYTE * 10u).toLong()
        shadowOf(activityManager).setMemoryInfo(memoryInfo)
        // availMem * 0.2 = MAX_BINARY_BYTE * 2, which is > MAX_BINARY_BYTE
        assertEquals(MAX_BINARY_BYTE, context.getSafeMemoryLimit(Limits.LimitOperationType.BINARY))
    }

    @Test
    fun testIsMemorySufficient() {
        val memoryInfo = ActivityManager.MemoryInfo()
        memoryInfo.availMem = 1000L
        shadowOf(activityManager).setMemoryInfo(memoryInfo)

        // limit = 1000 * 0.5 = 500
        assertTrue(context.isMemorySufficient(memoryWanted = 400u, maxMemory = 600u, maxRatio = 0.5f))
        assertFalse(context.isMemorySufficient(memoryWanted = 600u, maxMemory = 600u, maxRatio = 0.5f))
        assertFalse(context.isMemorySufficient(memoryWanted = 400u, maxMemory = 300u, maxRatio = 0.5f))
    }

    @Test
    fun testIsMemorySufficientWithType() {
        val memoryInfo = ActivityManager.MemoryInfo()
        memoryInfo.availMem = 1000L
        shadowOf(activityManager).setMemoryInfo(memoryInfo)

        // KDF: ratio 0.75, limit 500
        assertTrue(context.isMemorySufficient(400u, Limits.LimitOperationType.KDF))
        assertFalse(context.isMemorySufficient(800u, Limits.LimitOperationType.KDF))
    }

    @Test
    fun testGetKdfLimits() {
        val limits = context.getKdfLimits()
        assertNotNull(limits)
        assertTrue(limits.parallelism > 0)
    }

    @Test
    fun testGetLimits() {
        val limits = context.getLimits()
        assertNotNull(limits)
        assertTrue(limits.parallelism > 0)
        assertNotNull(limits.isMemorySufficient)
    }

    @Test
    fun testGetSafeParallelismLimit() {
        val parallelism = getSafeParallelismLimit()
        assertTrue(parallelism > 0)
        assertEquals(Runtime.getRuntime().availableProcessors().toLong(), parallelism)
    }

    @Test
    fun testAndroidPrivilegedAppDisplaysAppNameAndPreservesEquality() {
        val fingerprints = setOf("AA:BB:CC")
        val withName = AndroidPrivilegedApp("mark.via.gp", fingerprints, appName = "Via")
        val fromJson = AndroidPrivilegedApp("mark.via.gp", fingerprints)
        val sameAsPackage = AndroidPrivilegedApp("mark.via.gp", fingerprints, appName = "mark.via.gp")

        assertEquals("Via - mark.via.gp ([AA:BB:CC])", withName.toString())
        assertEquals("mark.via.gp ([AA:BB:CC])", fromJson.toString())
        assertEquals("mark.via.gp ([AA:BB:CC])", sameAsPackage.toString())
        assertEquals(fromJson, withName)
        assertEquals(fromJson.hashCode(), withName.hashCode())
        assertTrue(listOf(fromJson).contains(withName))

        val roundTripped = AndroidPrivilegedApp.extractPrivilegedApps(
            AndroidPrivilegedApp.toJsonObject(listOf(withName))
        )
        assertEquals(listOf(fromJson), roundTripped)
    }

    @Test
    fun testBuildAndroidPrivilegedAppPopulatesAppName() {
        val packageName = "com.example.browser"
        val certBytes = Base64.getDecoder().decode(
            "MIIBvDCCASWgAwIBAgIICaN8d1a+XvkwDQYJKoZIhvcNAQELBQAwDzENMAsGA1UEAxMEVGVzdDAeFw0yNjEyMTcxNzA3NDRaFw0yNzEyMTcxNzA3NDRaMA8xDTALBgNVBAMTBFRlc3QwgZ8wDQYJKoZIhvcNAQEBBQADgY0AMIGJAoGBAJ/VvuXYU7hHGiB6/LvWOHBhMS6AzBBE5BAwYGLUnFErdEGotzW02mYwac4YIsaiV1oEbcM4QxHx78OHxHMtQjCwD9LZmX79aXAsX6n6utlzxi4n5Y916dPtemNR4zYr0tjsBmJqTgJ6NYXQqHp8a6GbYCX0Vk/nv2qCEr+o3RrjAgMBAAGjITAfMB0GA1UdDgQWBBSan4naj/Rt9iPmGAeGkxKDo5mMnDANBgkqhkiG9w0BAQsFAAOBgQB61pAGUBK1N79whDoORmHWIgfhS71FqnaA95l2lQ/U1SbiX3Je+3uQHEmgR7C4QeJPsjj/8BIcpYeFQeH8O22tb0UixoGRsqpZf4wsUyGVJetF2W/sGhg2tdytVSBqi8u9rTGhX2HYYZZ1z+CTDwsR+mSSEgxOQWeUBNBfYBuYqg=="
        )
        val info = SigningInfo().also {
            shadowOf(it).setSignatures(arrayOf(Signature(certBytes)))
        }
        val packageInfo = PackageInfo().apply {
            this.packageName = packageName
            applicationInfo = ApplicationInfo().apply {
                this.packageName = packageName
                nonLocalizedLabel = "Example Browser"
            }
            signingInfo = info
        }
        shadowOf(context.packageManager).installPackage(packageInfo)

        val app = AppUtil.buildAndroidPrivilegedApp(context.packageManager, packageName)
        assertNotNull(app)
        assertEquals("Example Browser", app?.appName)
        assertTrue(app.toString().startsWith("Example Browser - com.example.browser ("))
    }
}
