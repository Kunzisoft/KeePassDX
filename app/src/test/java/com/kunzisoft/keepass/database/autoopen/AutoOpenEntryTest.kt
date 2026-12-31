/*
 * Copyright 2026 Jeremy Jamet / Kunzisoft.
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
package com.kunzisoft.keepass.database.autoopen

import android.net.Uri
import com.kunzisoft.keepass.database.autoopen.AutoOpenEntry.Companion.isAutomaticallyOpened
import com.kunzisoft.keepass.database.autoopen.AutoOpenEntry.Companion.isDeviceAllowed
import com.kunzisoft.keepass.database.autoopen.AutoOpenEntry.Companion.toAutoOpenEntry
import com.kunzisoft.keepass.database.autoopen.AutoOpenEntry.Companion.toContentUri
import com.kunzisoft.keepass.database.element.DateInstant
import com.kunzisoft.keepass.database.element.Field
import com.kunzisoft.keepass.database.element.security.ProtectedString
import com.kunzisoft.keepass.model.EntryInfo
import com.kunzisoft.keepass.utils.UriUtil.isSameDocument
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoOpenEntryTest {

    private val devices = setOf("Pixel")

    private fun buildEntry(modify: EntryInfo.() -> Unit = {}) = EntryInfo().apply {
        title = "Work"
        url = LOCATION
        password = "secret".toCharArray()
        modify()
    }

    @Test
    fun testOnlyContentLocations() {
        assertEquals(Uri.parse(LOCATION), LOCATION.toContentUri())
        assertEquals(Uri.parse(LOCATION), " $LOCATION ".toContentUri())
        listOf("", "Work.kdbx", "{DB_DIR}/sub/Work.kdbx", "C:\\Work.kdbx", "file:///home/Work.kdbx",
            "kdbx://Work.kdbx", "pcloudall://Work.kdbx", "https://example.org", "content://"
        ).forEach { assertNull(it, it.toContentUri()) }
    }

    @Test
    fun testDeviceWithIdOfKeepass2Android() {
        val names = setOf("Google Pixel 9a")
        assertTrue(isDeviceAllowed("Google Pixel 9a (0123456789abcdef)", names))
        assertFalse(isDeviceAllowed("!Google Pixel 9a (0123456789abcdef)", names))
        assertFalse(isDeviceAllowed("Google Pixel 9 (0123456789abcdef)", names))
        assertFalse(isDeviceAllowed("Google Pixel 9a (work)", names))
    }

    @Test
    fun testDeviceSameRulesAsKeePassXC() {
        assertTrue(isDeviceAllowed("", devices))
        assertTrue(isDeviceAllowed("desktop, pixel", devices))
        assertFalse(isDeviceAllowed("desktop", devices))
        assertTrue(isDeviceAllowed("!desktop", devices))
        assertFalse(isDeviceAllowed("!desktop, !Pixel", devices))
        assertFalse(isDeviceAllowed("Pixel, !Pixel", devices))
    }

    @Test
    fun testEntry() {
        val entry = buildEntry { username = KEY_LOCATION }.toAutoOpenEntry()!!
        assertEquals(Uri.parse(LOCATION), entry.databaseUri)
        assertEquals(Uri.parse(KEY_LOCATION), entry.keyFileUri)
        assertArrayEquals("secret".toCharArray(), entry.password)
        assertFalse(entry.toString().contains("secret"))
        // A key file of another device is known but can't be used
        val otherKey = buildEntry { username = "/keys/work.keyx" }.toAutoOpenEntry()!!
        assertNotNull(otherKey.keyFileLocation)
        assertNull(otherKey.keyFileUri)
    }

    @Test
    fun testIgnoredEntries() {
        assertNull(buildEntry { url = "" }.toAutoOpenEntry())
        assertNull(buildEntry { password = CharArray(0) }.toAutoOpenEntry())
        assertTrue(buildEntry().isAutomaticallyOpened(devices))
        assertFalse(buildEntry {
            expires = true
            expiryTime = DateInstant("2000-01-01T00:00Z")
        }.isAutomaticallyOpened(devices))
        assertFalse(buildEntry {
            customFields.add(Field("Enabled", ProtectedString(false, "False")))
        }.isAutomaticallyOpened(devices))
        assertFalse(buildEntry {
            customFields.add(Field("IfDevice", ProtectedString(false, "desktop")))
        }.isAutomaticallyOpened(devices))
    }

    @Test
    fun testSameDocument() {
        val encoded = Uri.parse(LOCATION)
        assertTrue(encoded.isSameDocument(Uri.parse(LOCATION.replace("%2F", "/").replace("%3A", ":")
            .replace("sync/", "sync%2F"))))
        assertFalse(encoded.isSameDocument(Uri.parse(KEY_LOCATION)))
        assertFalse(encoded.isSameDocument(Uri.parse(LOCATION.replace("externalstorage", "other"))))
        assertFalse(encoded.isSameDocument(null))
    }

    companion object {
        private const val PREFIX = "content://com.android.externalstorage.documents/document/"
        private const val LOCATION = PREFIX + "primary%3Async%2FWork.kdbx"
        private const val KEY_LOCATION = PREFIX + "primary%3Async%2Fwork.keyx"
    }
}
