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

import android.net.Uri
import com.kunzisoft.keepass.utils.UriUtil.isSameDocument
import com.kunzisoft.keepass.utils.decodeUri
import java.util.UUID

/**
 * Databases currently open in the app, in opening order.
 *
 * One of them is the [current] one, used when nothing more specific is requested.
 * Everything that must stay linked to a database (screen, task, entry selected from another app)
 * has to keep its [ContextualDatabase.databaseId] and retrieve it with [get].
 */
object OpenDatabases {

    private val databases = LinkedHashMap<UUID, ContextualDatabase>()
    private var currentId: UUID? = null

    /**
     * Database used by default, null if no database is open
     */
    val current: ContextualDatabase?
        @Synchronized get() = currentId?.let { databases[it] }

    /**
     * Snapshot of all the open databases
     */
    val all: List<ContextualDatabase>
        @Synchronized get() = databases.values.toList()

    val isEmpty: Boolean
        @Synchronized get() = databases.isEmpty()

    /**
     * Open database with this [databaseId], null if it's not open or no longer open
     */
    @Synchronized
    operator fun get(databaseId: UUID?): ContextualDatabase? {
        return databaseId?.let { databases[it] }
    }

    @Synchronized
    fun findByUri(databaseUri: Uri?): ContextualDatabase? {
        return databaseUri?.let { databases.values.find { it.fileUri?.isSameDocument(databaseUri) == true } }
    }

    /**
     * Add an opened [database], the first one is always the current one
     */
    @Synchronized
    fun add(database: ContextualDatabase, makeCurrent: Boolean = true) {
        databases[database.databaseId] = database
        if (makeCurrent || current == null)
            currentId = database.databaseId
    }

    /**
     * Change the current database, return false if it's not open
     */
    @Synchronized
    fun setCurrent(databaseId: UUID): Boolean {
        if (!databases.containsKey(databaseId))
            return false
        currentId = databaseId
        return true
    }

    /**
     * Remove a database, if it was the current one, the last opened takes its place
     */
    @Synchronized
    fun remove(database: ContextualDatabase) {
        databases.remove(database.databaseId)
        if (currentId == database.databaseId)
            currentId = databases.keys.lastOrNull()
    }

    /**
     * All the open databases, starting with [first] or by default the current one
     */
    @Synchronized
    fun startingWith(first: ContextualDatabase? = current): List<ContextualDatabase> {
        return databases.values.sortedByDescending { it.databaseId == first?.databaseId }
    }

    /**
     * Database linked to an element with [databaseId], null if this database is closed.
     * Only an element without id can use the [default] database.
     */
    fun getOrDefault(databaseId: UUID?, default: ContextualDatabase?): ContextualDatabase? {
        return if (databaseId == null) default else get(databaseId)
    }

    /**
     * Name to distinguish [database] from the other open databases,
     * null if it has neither a name nor a file.
     */
    fun getLabel(database: ContextualDatabase): String? {
        val name = database.name.ifBlank { null }
        val fileName = database.fileUri?.toString()?.decodeUri()
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.ifBlank { null }
        val isAmbiguous = all.any {
            it.databaseId != database.databaseId && it.name == database.name
        }
        return when {
            name == null -> fileName
            isAmbiguous && fileName != null -> "$name ($fileName)"
            else -> name
        }
    }

    /**
     * Database in which new data can be saved, [preferred] if possible.
     * Return [preferred] itself, read only, when there is no other choice.
     */
    fun writableOr(preferred: ContextualDatabase?): ContextualDatabase? {
        return if (preferred?.isReadOnly == false)
            preferred
        else
            writable.firstOrNull() ?: preferred
    }

    /**
     * Databases in which data can be saved, starting with the current one
     */
    val writable: List<ContextualDatabase>
        get() = startingWith().filter { it.loaded && !it.isReadOnly }
}
