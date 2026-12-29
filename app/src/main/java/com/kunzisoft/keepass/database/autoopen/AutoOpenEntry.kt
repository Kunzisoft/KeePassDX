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
import com.kunzisoft.keepass.database.ContextualDatabase
import com.kunzisoft.keepass.database.element.node.NodeIdUUID
import com.kunzisoft.keepass.model.EntryInfo
import com.kunzisoft.keepass.utils.clear
import com.kunzisoft.keepass.utils.decodeUri
import com.kunzisoft.keepass.utils.parseUri
import java.util.UUID

/**
 * Description of another database in an entry, compatible with the KeePass plugin KeeAutoExec,
 * KeePassXC and Keepass2Android:
 *  - URL contains the location of the database
 *  - Password contains its password
 *  - UserName contains the location of its key file
 *  - "IfDevice" is an optional list of devices, excluded if they start with "!"
 *  - "Enabled" is optionally "False"
 *
 * Only the "content://" locations can be used on Android, always as they are written.
 * The other ones (path, cloud of another app) are for other devices or apps.
 */
class AutoOpenEntry(
    val entryId: UUID,
    val title: String,
    val databaseUri: Uri,
    val keyFileLocation: String?,
    val password: CharArray?
) {
    val keyFileUri: Uri?
        get() = keyFileLocation?.toContentUri()

    fun clear() {
        password?.clear()
    }

    // Never the password
    override fun toString(): String = "AutoOpenEntry($entryId)"

    companion object {
        private const val AUTO_OPEN_GROUP = "AutoOpen"
        private const val IF_DEVICE_FIELD = "IfDevice"
        private const val ENABLED_FIELD = "Enabled"
        private const val EXCLUSION = "!"
        private const val CONTENT_SCHEME = "content://"

        // Keepass2Android adds an id, different for each app, after the name of the device
        private val DEVICE_ID_SUFFIX = Regex("\\s*\\([0-9a-fA-F]{1,16}\\)$")

        /**
         * Retrieve the entries of the "AutoOpen" group of the [database]
         * that must be opened on this device
         */
        fun getFrom(
            database: ContextualDatabase,
            deviceNames: Set<String>
        ): List<AutoOpenEntry> {
            return database.rootGroup
                ?.getChildGroups()
                ?.filter { it.title.equals(AUTO_OPEN_GROUP, ignoreCase = true) }
                ?.filter { !database.groupIsInRecycleBin(it) }
                ?.flatMap { it.getChildEntries() }
                ?.map { database.getEntryInfoFrom(it) }
                ?.filter { it.isAutomaticallyOpened(deviceNames) }
                ?.mapNotNull { it.toAutoOpenEntry() }
                ?: listOf()
        }

        /**
         * Retrieve the entry explicitly requested by the user, in any group
         */
        fun getFrom(database: ContextualDatabase, entryId: UUID): AutoOpenEntry? {
            return database.getEntryById(NodeIdUUID(entryId))
                ?.let { database.getEntryInfoFrom(it) }
                ?.toAutoOpenEntry()
        }

        internal fun EntryInfo.toAutoOpenEntry(): AutoOpenEntry? {
            val databaseUri = url.toContentUri() ?: return null
            if (password.isEmpty() && username.isBlank())
                return null
            return AutoOpenEntry(
                entryId = nodeId.id,
                title = title.ifBlank { databaseUri.toString().decodeUri().substringAfterLast('/') },
                databaseUri = databaseUri,
                keyFileLocation = username.trim().ifEmpty { null },
                password = password.takeIf { it.isNotEmpty() }?.copyOf()
            )
        }

        internal fun EntryInfo.isAutomaticallyOpened(deviceNames: Set<String>): Boolean {
            return !(expires && expiryTime.isCurrentlyExpire())
                    && !getFieldValue(ENABLED_FIELD).equals("false", ignoreCase = true)
                    && isDeviceAllowed(getFieldValue(IF_DEVICE_FIELD), deviceNames)
        }

        /**
         * Location of a document that can be opened by this app, null for any other URL
         */
        fun String.toContentUri(): Uri? {
            return trim()
                .takeIf { it.startsWith(CONTENT_SCHEME, ignoreCase = true) }
                ?.parseUri()
                ?.takeIf { !it.authority.isNullOrEmpty() }
        }

        private fun EntryInfo.getFieldValue(name: String): String {
            return customFields
                .firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?.protectedValue?.toString()?.trim() ?: ""
        }

        /**
         * Same rules as KeePassXC: an exclusion of this device always wins,
         * a list with only other exclusions allows it, a list of other devices does not.
         */
        internal fun isDeviceAllowed(ifDevice: String, deviceNames: Set<String>): Boolean {
            if (ifDevice.isBlank())
                return true
            fun isThisDevice(name: String): Boolean {
                val fullName = name.trim()
                val nameWithoutId = fullName.replace(DEVICE_ID_SUFFIX, "")
                return deviceNames.any {
                    it.equals(fullName, ignoreCase = true)
                            || it.equals(nameWithoutId, ignoreCase = true)
                }
            }
            val devices = ifDevice.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val (excluded, included) = devices.partition { it.startsWith(EXCLUSION) }
            if (excluded.any { isThisDevice(it.removePrefix(EXCLUSION)) })
                return false
            return excluded.isNotEmpty() || included.any { isThisDevice(it) }
        }
    }
}
