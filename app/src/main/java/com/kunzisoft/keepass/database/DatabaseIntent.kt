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

import android.content.Intent
import android.os.Bundle
import java.util.UUID

private const val EXTRA_DATABASE_ID = "com.kunzisoft.keepass.extra.DATABASE_ID"

private fun String?.toDatabaseId(): UUID? {
    return try {
        this?.let { UUID.fromString(it) }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/**
 * Link the intent to an open database, the element started must only use this one
 */
fun Intent.addDatabaseId(databaseId: UUID?): Intent {
    databaseId?.let { putExtra(EXTRA_DATABASE_ID, it.toString()) }
    return this
}

fun Intent.retrieveDatabaseId(): UUID? {
    return getStringExtra(EXTRA_DATABASE_ID).toDatabaseId()
}

fun Intent.removeDatabaseId() {
    removeExtra(EXTRA_DATABASE_ID)
}

fun Bundle.addDatabaseId(databaseId: UUID?): Bundle {
    databaseId?.let { putString(EXTRA_DATABASE_ID, it.toString()) }
    return this
}

fun Bundle.retrieveDatabaseId(): UUID? {
    return getString(EXTRA_DATABASE_ID).toDatabaseId()
}

fun Bundle.containsDatabaseId(): Boolean {
    return containsKey(EXTRA_DATABASE_ID)
}

fun Intent.containsDatabaseId(): Boolean {
    return hasExtra(EXTRA_DATABASE_ID)
}
