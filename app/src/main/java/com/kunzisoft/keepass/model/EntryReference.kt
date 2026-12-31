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
package com.kunzisoft.keepass.model

import com.kunzisoft.keepass.database.ContextualDatabase
import com.kunzisoft.keepass.database.OpenDatabases
import com.kunzisoft.keepass.database.element.node.NodeIdUUID
import java.util.UUID

/**
 * Identify an entry among all the open databases,
 * the same entry can exist in several of them (copy of a database)
 */
data class EntryReference(
    val databaseId: UUID?,
    val entryId: UUID
) {
    /**
     * Retrieve the entry, null if its database is closed
     */
    fun getEntryInfo(defaultDatabase: ContextualDatabase?): EntryInfo? {
        return OpenDatabases.getOrDefault(databaseId, defaultDatabase)
            ?.getEntryInfoById(NodeIdUUID(entryId))
    }
}

fun EntryInfo.toReference(): EntryReference {
    return EntryReference(databaseId, nodeId.id)
}

/**
 * true if it's the same node of the same database
 */
fun SortedNodeInfo.isSameNodeAs(other: SortedNodeInfo): Boolean {
    return nodeId == other.nodeId
            && (this as? EntryInfo)?.databaseId == (other as? EntryInfo)?.databaseId
}

/**
 * true if this node was found in another database than the one with [databaseId]
 */
fun SortedNodeInfo.isFromAnotherDatabase(databaseId: UUID): Boolean {
    val nodeDatabaseId = (this as? EntryInfo)?.databaseId
    return nodeDatabaseId != null && nodeDatabaseId != databaseId
}
