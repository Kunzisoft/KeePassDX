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
import com.kunzisoft.keepass.utils.UriUtil.isSameDocument
import com.kunzisoft.keepass.utils.parseUri
import java.util.UUID

/**
 * Choices of the user for the "AutoOpen" entries on this device.
 * The database to open is only defined by the URL of the entry, never by these preferences.
 */
class AutoOpenPreferences(context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /**
     * Files opened from an entry, only used to not release their permission
     */
    val filesInUse: List<Uri>
        get() = preferences.getStringSet(FILES_KEY, null)?.mapNotNull { it.parseUri() } ?: listOf()

    fun addFileInUse(uri: Uri) {
        saveFilesInUse(filesInUse.filterNot { it.isSameDocument(uri) } + uri)
    }

    fun removeFileInUse(uri: Uri) {
        saveFilesInUse(filesInUse.filterNot { it.isSameDocument(uri) })
    }

    private fun saveFilesInUse(files: List<Uri>) {
        preferences.edit { putStringSet(FILES_KEY, files.map { it.toString() }.toSet()) }
    }

    /**
     * Never ask again the file of this entry when a database is opened
     */
    fun ignore(entryId: UUID) {
        preferences.edit {
            putStringSet(IGNORED_KEY, ignoredEntries + entryId.toString())
        }
    }

    fun isIgnored(entryId: UUID): Boolean {
        return ignoredEntries.contains(entryId.toString())
    }

    private val ignoredEntries: Set<String>
        get() = preferences.getStringSet(IGNORED_KEY, null) ?: setOf()

    fun clear() {
        preferences.edit { clear() }
    }

    companion object {
        private const val PREFERENCES_NAME = "auto_open"
        private const val FILES_KEY = "files"
        private const val IGNORED_KEY = "ignored"
    }
}
