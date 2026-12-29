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
package com.kunzisoft.keepass.utils

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import com.kunzisoft.keepass.R
import com.kunzisoft.keepass.app.database.FileDatabaseHistoryAction
import com.kunzisoft.keepass.database.OpenDatabases
import com.kunzisoft.keepass.database.autoopen.AutoOpenPreferences
import java.io.File


object UriUtil {

    fun Uri.getDocumentFile(context: Context): DocumentFile? {
        return try {
            when {
                this.withFileScheme() -> {
                    this.path?.let {
                        File(it).let { file ->
                            return DocumentFile.fromFile(file)
                        }
                    }
                }
                this.withContentScheme() -> {
                    DocumentFile.fromSingleUri(context, this)
                }
                else -> {
                    Log.e("FileData", "Content scheme not known")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to get document file", e)
            null
        }
    }

    private fun persistUriPermission(contentResolver: ContentResolver?,
                                     uri: Uri,
                                     release: Boolean,
                                     readOnly: Boolean) {
        try {
            // try to persist read and write permissions
            contentResolver?.apply {
                var readPermissionAllowed = false
                var writePermissionAllowed = false
                // Check current permissions allowed
                persistedUriPermissions.find { uriPermission ->
                    uriPermission.uri == uri
                }?.let { uriPermission ->
                    Log.d(TAG, "Check URI permission : $uriPermission")
                    if (uriPermission.isReadPermission) {
                        readPermissionAllowed = true
                    }
                    if (uriPermission.isWritePermission) {
                        writePermissionAllowed = true
                    }
                }

                // Release permission
                if (release) {
                    if (writePermissionAllowed) {
                        Log.d(TAG, "Release write permission : $uri")
                        val removeFlags: Int = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        releasePersistableUriPermission(uri, removeFlags)
                    }
                    if (readPermissionAllowed) {
                        Log.d(TAG, "Release read permission $uri")
                        val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        releasePersistableUriPermission(uri, takeFlags)
                    }
                }

                // Take missing permission
                if (!readPermissionAllowed) {
                    Log.d(TAG, "Take read permission $uri")
                    val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    takePersistableUriPermission(uri, takeFlags)
                }
                if (readOnly) {
                    if (writePermissionAllowed) {
                        Log.d(TAG, "Release write permission $uri")
                        val removeFlags: Int = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        releasePersistableUriPermission(uri, removeFlags)
                    }
                } else {
                    if (!writePermissionAllowed) {
                        Log.d(TAG, "Take write permission $uri")
                        val takeFlags: Int = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        takePersistableUriPermission(uri, takeFlags)
                    }
                }
            }
        } catch (e: Exception) {
            if (release)
                Log.e(TAG, "Unable to release persistable URI permission", e)
            else
                Log.e(TAG, "Unable to take persistable URI permission", e)
        }
    }

    fun ContentResolver.takeUriPermission(uri: Uri?, readOnly: Boolean = false) {
        uri?.let {
            persistUriPermission(this, it, false, readOnly)
        }
    }

    fun ContentResolver.releaseUriPermission(uri: Uri?) {
        uri?.let {
            persistUriPermission(this, it, release = true, readOnly = false)
        }
    }

    fun Context.releaseAllUnnecessaryPermissionUris() {
        applicationContext?.let { appContext ->
            val fileDatabaseHistoryAction = FileDatabaseHistoryAction.getInstance(appContext)
            fileDatabaseHistoryAction.getDatabaseFileList { databaseFileList ->
                val listToNotRemove = mutableListOf<Uri>()
                databaseFileList.forEach {
                    it.databaseUri?.let { databaseUri ->
                        listToNotRemove.add(databaseUri)
                    }
                    it.keyFileUri?.let { keyFileUri ->
                        listToNotRemove.add(keyFileUri)
                    }
                }
                // Databases still open must remain accessible even if not in the history
                OpenDatabases.all.forEach { database ->
                    database.fileUri?.let { listToNotRemove.add(it) }
                }
                // Files used by the "AutoOpen" entries
                listToNotRemove.addAll(AutoOpenPreferences(appContext).filesInUse)
                // Remove URI permission for not database files
                val resolver = appContext.contentResolver
                resolver.persistedUriPermissions.forEach { uriPermission ->
                    val uri = uriPermission.uri
                    if (!listToNotRemove.contains(uri))
                        resolver.releaseUriPermission(uri)
                }
            }
        }
    }

    /**
     * true if both URIs are for the same document, whatever their encoding or their permission
     */
    fun Uri.isSameDocument(other: Uri?): Boolean {
        if (this == other)
            return true
        if (other == null || authority != other.authority)
            return false
        val documentId = getDocumentIdOrNull()
        return documentId != null && documentId == other.getDocumentIdOrNull()
    }

    private fun Uri.getDocumentIdOrNull(): String? {
        return try {
            if (this.withContentScheme()) DocumentsContract.getDocumentId(this) else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * URI to use to open this document with a permission given by the user and still valid,
     * null if there is none
     */
    fun ContentResolver.getUriWithPermission(documentUri: Uri): Uri? {
        return persistedUriPermissions
            .firstOrNull { it.isReadPermission && it.uri.isSameDocument(documentUri) }
            ?.uri
    }

    fun Intent.getUri(key: String): Uri? {
        try {
            val clipData = this.clipData
            if (clipData != null) {
                if (clipData.description.label == key) {
                    if (clipData.itemCount == 1) {
                        val clipItem = clipData.getItemAt(0)
                        if (clipItem != null) {
                            return clipItem.uri
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return this.getParcelableExtraCompat(key)
        }
        return null
    }

    fun Context.openUrl(url: String?) {
        try {
            if (!url.isNullOrEmpty()) {
                // Default http:// if no protocol specified
                val newUrl = if (!url.contains("://")) {
                    "http://$url"
                } else {
                    url
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(newUrl))
                if (this !is Activity) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                this.startActivity(intent)
            }
        } catch (_: Exception) {
            Toast.makeText(this, R.string.no_url_handler, Toast.LENGTH_LONG).show()
        }
    }

    fun Context.openUrl(resId: Int) {
        this.openUrl(this.getString(resId))
    }

    private const val TAG = "UriUtil"
}
