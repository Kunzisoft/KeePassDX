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
package com.kunzisoft.keepass.database

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.kunzisoft.keepass.credentialprovider.EntrySelectionHelper.addEntries
import com.kunzisoft.keepass.credentialprovider.EntrySelectionHelper.retrieveAndRemoveEntries
import com.kunzisoft.keepass.database.helper.SearchHelper
import com.kunzisoft.keepass.database.search.SearchParameters
import com.kunzisoft.keepass.model.EntryInfo
import com.kunzisoft.keepass.services.ClipboardEntryNotificationService
import com.kunzisoft.keepass.utils.AppUtil.getLimits
import com.kunzisoft.keepass.utils.closeDatabase
import com.kunzisoft.keepass.utils.closeDatabases
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenDatabasesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun buildDatabase(name: String, vararg entriesTitles: String): ContextualDatabase {
        return ContextualDatabase().apply {
            fileUri = Uri.parse("content://test/$name.kdbx")
            createData(name, "Root", null)
            loaded = true
            val root = rootGroup!!
            entriesTitles.forEach { title ->
                createEntry()!!.also { entry ->
                    entry.title = title
                    addEntryTo(entry, root)
                }
            }
        }
    }

    @After
    fun tearDown() {
        OpenDatabases.all.forEach { OpenDatabases.remove(it) }
    }

    @Test
    fun testCurrentDatabase() {
        val first = buildDatabase("first")
        val second = buildDatabase("second")
        assertNull(OpenDatabases.current)
        OpenDatabases.add(first)
        OpenDatabases.add(second, makeCurrent = false)
        assertSame(first, OpenDatabases.current)
        assertTrue(OpenDatabases.setCurrent(second.databaseId))
        assertEquals(listOf(second, first), OpenDatabases.startingWith())
        OpenDatabases.remove(second)
        assertSame(first, OpenDatabases.current)
        assertFalse(OpenDatabases.setCurrent(second.databaseId))
        OpenDatabases.remove(first)
        assertNull(OpenDatabases.current)
    }

    @Test
    fun testClosedDatabaseIsNeverReplacedByAnotherOne() {
        val first = buildDatabase("first")
        val second = buildDatabase("second")
        OpenDatabases.add(first)
        assertNull(OpenDatabases.getOrDefault(second.databaseId, first))
        assertSame(first, OpenDatabases.getOrDefault(null, first))
    }

    @Test
    fun testWritableDatabase() {
        val readOnly = buildDatabase("readOnly").apply { isReadOnly = true }
        val writable = buildDatabase("writable")
        OpenDatabases.add(readOnly)
        assertSame(readOnly, OpenDatabases.writableOr(readOnly))
        OpenDatabases.add(writable, makeCurrent = false)
        assertSame(writable, OpenDatabases.writableOr(readOnly))
        assertEquals(listOf(writable), OpenDatabases.writable)
    }

    @Test
    fun testSearchInAllDatabases() {
        val first = buildDatabase("first", "Mail", "Bank")
        val second = buildDatabase("second", "Mail")
        OpenDatabases.add(first)
        OpenDatabases.add(second)
        val parameters = SearchParameters().apply {
            searchQuery = "mail"
            searchInTitles = true
        }
        val results = first.createSearchGroupInfo(parameters).also {
            SearchHelper.addSearchResultsFromOtherDatabases(it, first, parameters)
        }.getSearchResults()
        assertEquals(listOf(first.databaseId, second.databaseId), results.map { it.databaseId })
        assertTrue(results[1].path!!.startsWith("second"))
    }

    @Test
    fun testEntriesReturnedFromTheirOwnDatabase() {
        val first = buildDatabase("first", "A")
        // Same ids in two databases, as a copy of a file
        val second = buildDatabase("second", "B")
        OpenDatabases.add(first)
        OpenDatabases.add(second)
        fun ContextualDatabase.firstEntry(): EntryInfo =
            getEntryInfoFrom(rootGroup!!.getChildEntries().first())
        val entries = listOf(second.firstEntry(), first.firstEntry())
        assertEquals(
            listOf("B", "A"),
            Intent().addEntries(entries).retrieveAndRemoveEntries(first).map { it.title }
        )
        // Nothing from another database if it was closed
        val intent = Intent().addEntries(entries)
        OpenDatabases.remove(second)
        assertEquals(listOf("A"), intent.retrieveAndRemoveEntries(first).map { it.title })
    }

    @Test
    fun testCloseOnlyOneDatabase() {
        val first = buildDatabase("first")
        val second = buildDatabase("second")
        OpenDatabases.add(first)
        OpenDatabases.add(second)
        val firstFile = File(first.getBinaryDir(context), "file").apply { writeText("first") }
        val secondFile = File(second.getBinaryDir(context), "file").apply { writeText("second") }

        context.closeDatabase(second)
        // The notification with the OTP of an entry must not remain
        val stoppedServices = generateSequence {
            shadowOf(context as Application).nextStoppedService
        }.map { it.component?.className }.toList()
        assertTrue(stoppedServices.contains(ClipboardEntryNotificationService::class.java.name))
        assertFalse(second.loaded)
        assertFalse(secondFile.exists())
        assertTrue(first.loaded)
        assertTrue(firstFile.exists())

        context.closeDatabases()
        assertTrue(OpenDatabases.isEmpty)
        assertFalse(first.loaded)
        assertFalse(firstFile.exists())
    }

    @Test
    fun testClosedDatabaseNeverErasesFile() {
        val database = buildDatabase("first")
        database.close(context)
        var fileOpened = false
        assertThrows(Exception::class.java) {
            database.saveData(
                cacheFile = File.createTempFile("test", null, context.cacheDir),
                databaseOutputStream = { fileOpened = true; null },
                masterCredential = null,
                challengeResponseRetriever = { _, _ -> ByteArray(0) },
                limits = context.getLimits()
            )
        }
        assertFalse(fileOpened)
    }
}
