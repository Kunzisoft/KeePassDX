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
import com.kunzisoft.keepass.settings.PreferencesUtil
import com.kunzisoft.keepass.utils.UriUtil.isSameDocument
import com.kunzisoft.keepass.utils.parseUri
import java.util.UUID

/**
 * Choices of the user for the "AutoOpen" entries on this device.
 * The database to open is only defined by the URL of the entry, never by these preferences.
 */
class AutoOpenPreferences(private val context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /**
     * Databases and key files opened from an entry, only used to not release their permission
     */
    val filesInUse: List<Uri>
        get() = getFiles(DATABASES_KEY) + getFiles(KEY_FILES_KEY)

    /**
     * Keep the location of a database, only if the user allows to remember it
     */
    fun addDatabaseInUse(uri: Uri) {
        if (PreferencesUtil.rememberDatabaseLocations(context))
            addFile(DATABASES_KEY, uri)
    }

    /**
     * Keep the location of a key file, only if the user allows to remember it
     */
    fun addKeyFileInUse(uri: Uri) {
        if (PreferencesUtil.rememberDatabaseLocations(context)
            && PreferencesUtil.rememberKeyFileLocations(context))
            addFile(KEY_FILES_KEY, uri)
    }

    fun removeDatabaseInUse(uri: Uri) {
        saveFiles(DATABASES_KEY, getFiles(DATABASES_KEY).filterNot { it.isSameDocument(uri) })
    }

    fun clearKeyFilesInUse() {
        preferences.edit { remove(KEY_FILES_KEY) }
    }

    private fun getFiles(key: String): List<Uri> {
        return preferences.getStringSet(key, null)?.mapNotNull { it.parseUri() } ?: listOf()
    }

    private fun addFile(key: String, uri: Uri) {
        saveFiles(key, getFiles(key).filterNot { it.isSameDocument(uri) } + uri)
    }

    private fun saveFiles(key: String, files: List<Uri>) {
        preferences.edit { putStringSet(key, files.map { it.toString() }.toSet()) }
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
        private const val DATABASES_KEY = "files"
        private const val KEY_FILES_KEY = "key_files"
        private const val IGNORED_KEY = "ignored"
    }
}
