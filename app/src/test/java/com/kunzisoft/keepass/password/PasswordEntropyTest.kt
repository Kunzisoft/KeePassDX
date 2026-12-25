package com.kunzisoft.keepass.password

import android.graphics.Color
import android.os.Looper
import com.kunzisoft.keepass.view.PasswordTextFieldView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PasswordEntropyTest {

    @Test
    fun testShieldRemainsTransparentWhileEntropyCalculates() {
        val initLatch = CountDownLatch(1)
        val entropyCalculator = PasswordEntropy {
            initLatch.countDown()
        }
        waitForMainLooper(initLatch)

        val emissions = mutableListOf<PasswordEntropy.EntropyStrength>()
        val resultLatch = CountDownLatch(2)
        entropyCalculator.getEntropyStrength("Correct-Horse-99!Battery#Staple") { result ->
            emissions.add(result)
            resultLatch.countDown()
        }

        // First synchronous emission represents in-flight calculation and must not show red.
        assertEquals(1, emissions.size)
        assertTrue(emissions[0].isCalculating)
        assertEquals(Color.TRANSPARENT, PasswordTextFieldView.resolveIndicatorColor(emissions[0]))

        waitForMainLooper(resultLatch)
        assertEquals(2, emissions.size)
        assertFalse(emissions[1].isCalculating)
        assertEquals(
            emissions[1].strength.color,
            PasswordTextFieldView.resolveIndicatorColor(emissions[1])
        )
    }

    private fun waitForMainLooper(latch: CountDownLatch) {
        val deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(10)
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (latch.count > 0) {
                Thread.sleep(20)
            }
        }
        assertEquals("Timed out waiting for async entropy calculation", 0L, latch.count)
    }
}
