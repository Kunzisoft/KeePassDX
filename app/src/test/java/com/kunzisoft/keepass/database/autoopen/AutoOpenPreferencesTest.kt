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

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.kunzisoft.keepass.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoOpenPreferencesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = AutoOpenPreferences(context)
    private val database = Uri.parse("content://test/document/work.kdbx")
    private val keyFile = Uri.parse("content://test/document/work.keyx")

    private fun remember(databases: Boolean, keyFiles: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putBoolean(context.getString(R.string.remember_database_locations_key), databases)
            putBoolean(context.getString(R.string.remember_keyfile_locations_key), keyFiles)
        }
    }

    private fun addFiles() {
        preferences.addDatabaseInUse(database)
        preferences.addKeyFileInUse(keyFile)
    }

    @Test
    fun testLocationsRemembered() {
        remember(databases = true, keyFiles = true)
        addFiles()
        addFiles()
        assertEquals(listOf(database, keyFile), preferences.filesInUse)
        preferences.clearKeyFilesInUse()
        assertEquals(listOf(database), preferences.filesInUse)
        preferences.removeDatabaseInUse(database)
        assertTrue(preferences.filesInUse.isEmpty())
    }

    @Test
    fun testKeyFileLocationNotRemembered() {
        remember(databases = true, keyFiles = false)
        addFiles()
        assertEquals(listOf(database), preferences.filesInUse)
    }

    @Test
    fun testNoLocationRemembered() {
        remember(databases = false, keyFiles = true)
        addFiles()
        assertTrue(preferences.filesInUse.isEmpty())
    }
}
