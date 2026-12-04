/*
 * Copyright 2019 Jeremy Jamet / Kunzisoft.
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
package com.kunzisoft.keepass.database.action

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import com.kunzisoft.keepass.utils.getUriInputStream
import java.io.InputStream

internal fun Uri.isGoogleDriveDocument(): Boolean =
    scheme == "content" && authority == "com.google.android.apps.docs.storage"

/**
 * Google Drive can return the old cached stream on the first access.
 * Request refresh, prime the provider with a bounded encrypted read, then reopen.
 * This is best effort: the provider does not guarantee server freshness.
 * Other providers and local files retain their original behavior.
 */
internal fun ContentResolver.getFreshDatabaseInputStream(uri: Uri?): InputStream? {
    if (uri == null || !uri.isGoogleDriveDocument() ||
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return getUriInputStream(uri)

    val columns = arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        DocumentsContract.Document.COLUMN_SIZE)
    fun probeMetadata() {
        try {
            query(uri, columns, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    for (column in columns) {
                        val index = cursor.getColumnIndex(column)
                        if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index)
                    }
                }
            }
        } catch (_: Exception) {
            // Metadata may be unavailable offline.
        }
    }
    fun requestRefresh() {
        probeMetadata()
        try {
            refresh(uri, null, null)
        } catch (_: Exception) {
            // Unsupported or offline provider: normal stream access remains available.
        }
        probeMetadata()
    }

    requestRefresh()
    try {
        getUriInputStream(uri)?.use { stream ->
            val buffer = ByteArray(64 * 1024)
            var remaining = 8 * 1024 * 1024
            while (remaining > 0) {
                val count = stream.read(buffer, 0, minOf(buffer.size, remaining))
                if (count <= 0) break
                remaining -= count
            }
        }
    } catch (_: Exception) {
        // The definitive open below reports any actual read failure.
    }
    // Give an asynchronous provider refresh a short opportunity to complete.
    // This runs on the database worker, not the UI thread.
    try {
        Thread.sleep(750L)
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        throw e
    }
    requestRefresh()
    return getUriInputStream(uri)
}
