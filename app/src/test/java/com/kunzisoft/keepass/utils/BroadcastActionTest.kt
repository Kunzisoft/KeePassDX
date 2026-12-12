package com.kunzisoft.keepass.utils

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BroadcastActionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testSendInternalBroadcastWithAction() {
        context.sendInternalBroadcast(LOCK_ACTION)

        val broadcastIntents = shadowOf(context as Application).broadcastIntents
        assertEquals(1, broadcastIntents.size)
        val sentIntent = broadcastIntents[0]
        assertEquals(LOCK_ACTION, sentIntent.action)
        assertEquals(context.packageName, sentIntent.`package`)
    }

    @Test
    fun testSendInternalBroadcastWithIntent() {
        val intent = Intent(LOCK_ACTION)
        context.sendInternalBroadcast(intent)

        val broadcastIntents = shadowOf(context as Application).broadcastIntents
        assertEquals(1, broadcastIntents.size)
        val sentIntent = broadcastIntents[0]
        assertEquals(LOCK_ACTION, sentIntent.action)
        assertEquals(context.packageName, sentIntent.`package`)
    }
}
