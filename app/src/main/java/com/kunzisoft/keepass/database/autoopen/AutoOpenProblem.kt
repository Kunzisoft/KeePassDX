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
import android.os.Parcelable
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.parcelize.Parcelize

/**
 * Database of an "AutoOpen" entry that could not be opened
 */
@Parcelize
data class AutoOpenProblem(
    // Database containing the entry
    val databaseId: UUID,
    val entryId: UUID,
    val title: String,
    val type: Type,
    // Location written in the entry
    val databaseUri: Uri,
    // The user has requested this entry, not only the opening of its database
    val requested: Boolean,
    val message: String? = null
) : Parcelable {
    enum class Type {
        // The app has no permission on the file
        DATABASE_ACCESS_NEEDED,
        KEY_FILE_ACCESS_NEEDED,
        HARDWARE_KEY_NEEDED,
        ERROR,
        // The database is open but the entry still contains the previous location
        URL_NOT_SAVED
    }
}

/**
 * Problems not yet shown to the user
 */
object AutoOpenProblems {

    private val _problems = MutableStateFlow<List<AutoOpenProblem>>(listOf())
    val problems: StateFlow<List<AutoOpenProblem>> = _problems.asStateFlow()

    fun add(newProblems: List<AutoOpenProblem>) {
        _problems.update { (it + newProblems).distinct() }
    }

    fun remove(problem: AutoOpenProblem) {
        _problems.update { it - problem }
    }

    /**
     * Remove the problems of the entries of a database, before opening them again
     */
    fun removeAll(databaseId: UUID) {
        _problems.update { problems -> problems.filterNot { it.databaseId == databaseId } }
    }

    fun clear() {
        _problems.value = listOf()
    }
}
