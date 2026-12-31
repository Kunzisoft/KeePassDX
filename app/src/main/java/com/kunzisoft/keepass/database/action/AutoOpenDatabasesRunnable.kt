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
package com.kunzisoft.keepass.database.action

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.kunzisoft.keepass.app.database.AppDatabase
import com.kunzisoft.keepass.app.database.FileDatabaseHistoryEntity
import com.kunzisoft.keepass.database.ContextualDatabase
import com.kunzisoft.keepass.database.MainCredential
import com.kunzisoft.keepass.database.OpenDatabases
import com.kunzisoft.keepass.database.autoopen.AutoOpenEntry
import com.kunzisoft.keepass.database.autoopen.AutoOpenPreferences
import com.kunzisoft.keepass.database.autoopen.AutoOpenProblem
import com.kunzisoft.keepass.database.element.node.NodeIdUUID
import com.kunzisoft.keepass.database.helper.getLocalizedMessage
import com.kunzisoft.keepass.model.EntryInfo
import com.kunzisoft.keepass.settings.PreferencesUtil
import com.kunzisoft.keepass.tasks.ActionRunnable
import com.kunzisoft.keepass.tasks.ProgressTaskUpdater
import com.kunzisoft.keepass.utils.UriUtil.getUriWithPermission
import com.kunzisoft.keepass.utils.UriUtil.isSameDocument
import com.kunzisoft.keepass.utils.clear
import com.kunzisoft.keepass.utils.parseUri
import java.util.UUID

/**
 * Open the databases described in the "AutoOpen" group of [mDatabase], then those of the
 * databases opened in this way. If [mRequestedEntryId] is defined, only open the database
 * of this entry of [mDatabase], in any group.
 *
 * [mSelectedUri] is the file selected by the user for the requested entry. It's written in the
 * URL of the entry with [mUpdateUrl], only after the database was correctly opened with it.
 *
 * A database that can't be opened never makes this action fail, it is added to [problems].
 * The caller must add [openedDatabases] to the open ones.
 */
class AutoOpenDatabasesRunnable(
    private val context: Context,
    private val mDatabase: ContextualDatabase,
    private val mRequestedEntryId: UUID? = null,
    private val mSelectedUri: Uri? = null,
    private val mRequestedByUser: Boolean = false,
    private val mUpdateUrl: (EntryInfo) -> Result,
    private val progressTaskUpdater: ProgressTaskUpdater?
) : ActionRunnable() {

    private val mOpenedDatabases = mutableListOf<ContextualDatabase>()
    val openedDatabases: List<ContextualDatabase> get() = mOpenedDatabases

    /**
     * Database of the requested entry, just opened or already open
     */
    var requestedDatabaseId: UUID? = null
        private set

    private val mProblems = mutableListOf<AutoOpenProblem>()
    val problems: List<AutoOpenProblem> get() = mProblems

    private val mPreferences = AutoOpenPreferences(context)
    private val mHistory: List<FileDatabaseHistoryEntity> by lazy {
        AppDatabase.getDatabase(context).fileDatabaseHistoryDao().getAll()
    }

    override fun onActionRun() {
        val databasesToCheck = ArrayDeque<ContextualDatabase>()
        if (mRequestedEntryId != null) {
            AutoOpenEntry.getFrom(mDatabase, mRequestedEntryId)?.let { entry ->
                openEntry(mDatabase, entry, mSelectedUri)?.let { databasesToCheck.addLast(it) }
            }
            if (!PreferencesUtil.isAutoOpenEnable(context))
                return
        } else {
            databasesToCheck.addLast(mDatabase)
        }
        while (databasesToCheck.isNotEmpty()) {
            val parent = databasesToCheck.removeFirst()
            AutoOpenEntry.getFrom(parent, getDeviceNames(context)).forEach { entry ->
                openEntry(parent, entry)?.let { databasesToCheck.addLast(it) }
            }
        }
    }

    private fun openEntry(
        parent: ContextualDatabase,
        entry: AutoOpenEntry,
        selectedUri: Uri? = null
    ): ContextualDatabase? {
        return try {
            openDatabase(parent, entry, selectedUri)
        } catch (e: Exception) {
            // Never prevent the other databases from being opened
            Log.e(TAG, "Unable to complete the opening of the database", e)
            addProblem(parent, entry, AutoOpenProblem.Type.ERROR, e.localizedMessage)
            null
        } finally {
            entry.clear()
        }
    }

    private fun openDatabase(
        parent: ContextualDatabase,
        entry: AutoOpenEntry,
        selectedUri: Uri?
    ): ContextualDatabase? {
        // Never open another file than the one of the URL or the one just selected
        val databaseUri = selectedUri
            ?.let { context.contentResolver.getUriWithPermission(it) ?: it }
            ?: context.contentResolver.getUriWithPermission(entry.databaseUri)
        findOpenDatabase(databaseUri ?: entry.databaseUri)?.let { alreadyOpen ->
            if (entry.entryId == mRequestedEntryId)
                requestedDatabaseId = alreadyOpen.databaseId
            if (selectedUri != null && alreadyOpen != parent)
                updateUrl(parent, entry, selectedUri)
            return null
        }
        if (databaseUri == null) {
            if (mRequestedByUser || !mPreferences.isIgnored(entry.entryId))
                addProblem(parent, entry, AutoOpenProblem.Type.DATABASE_ACCESS_NEEDED)
            return null
        }
        val history = mHistory.find {
            it.databaseUri.parseUri()?.isSameDocument(databaseUri) == true
        }
        if (history?.hardwareKey != null) {
            addProblem(parent, entry, AutoOpenProblem.Type.HARDWARE_KEY_NEEDED)
            return null
        }
        val keyFileUri = entry.keyFileLocation?.let {
            entry.keyFileUri?.let { context.contentResolver.getUriWithPermission(it) } ?: run {
                addProblem(parent, entry, AutoOpenProblem.Type.KEY_FILE_ACCESS_NEEDED)
                return null
            }
        }

        val database = ContextualDatabase()
        val credential = MainCredential(
            password = entry.password?.copyOf(),
            keyFileUri = keyFileUri
        )
        val loadResult = try {
            LoadDatabaseRunnable(
                context = context,
                mDatabase = database,
                mDatabaseUri = databaseUri,
                mMainCredential = credential,
                mChallengeResponseRetriever = { _, _ ->
                    throw UnsupportedOperationException("Hardware key not supported")
                },
                mReadonly = history?.readOnly
                    ?: PreferencesUtil.isReadOnlyEnabledByDefault(context),
                mAllowUserVerification = history?.userVerification
                    ?: parent.allowUserVerification,
                mFixDuplicateUUID = false,
                progressTaskUpdater = progressTaskUpdater
            ).apply { run() }.result
        } finally {
            credential.password?.clear()
        }
        if (!loadResult.isSuccess) {
            addProblem(
                parent, entry, AutoOpenProblem.Type.ERROR,
                loadResult.exception?.getLocalizedMessage(context.resources)
            )
            return null
        }
        // Before anything else that can fail, a loaded database must always be closed by the lock
        mOpenedDatabases.add(database)
        if (entry.entryId == mRequestedEntryId)
            requestedDatabaseId = database.databaseId
        mPreferences.addDatabaseInUse(databaseUri)
        keyFileUri?.let { mPreferences.addKeyFileInUse(it) }
        if (selectedUri != null)
            updateUrl(parent, entry, selectedUri)
        return database
    }

    /**
     * Write the location of the selected file in the entry, to use it the next time
     */
    private fun updateUrl(parent: ContextualDatabase, entry: AutoOpenEntry, selectedUri: Uri) {
        if (selectedUri.isSameDocument(entry.databaseUri))
            return
        val updateResult = if (parent.isReadOnly) null else
            parent.getEntryById(NodeIdUUID(entry.entryId))
                ?.let { parent.getEntryInfoFrom(it, raw = true) }
                ?.apply {
                    url = selectedUri.toString()
                    // Or the previous URL is saved in another field
                    appOrigin = null
                }
                ?.let { mUpdateUrl(it) }
        if (updateResult?.isSuccess != true)
            addProblem(
                parent, entry, AutoOpenProblem.Type.URL_NOT_SAVED,
                updateResult?.exception?.getLocalizedMessage(context.resources)
            )
    }

    private fun findOpenDatabase(databaseUri: Uri): ContextualDatabase? {
        return (listOf(mDatabase) + mOpenedDatabases)
            .find { it.fileUri?.isSameDocument(databaseUri) == true }
            ?: OpenDatabases.findByUri(databaseUri)
    }

    private fun addProblem(
        parent: ContextualDatabase,
        entry: AutoOpenEntry,
        type: AutoOpenProblem.Type,
        message: String? = null
    ) {
        mProblems.add(
            AutoOpenProblem(
                databaseId = parent.databaseId,
                entryId = entry.entryId,
                title = entry.title,
                type = type,
                databaseUri = entry.databaseUri,
                requested = mRequestedByUser && entry.entryId == mRequestedEntryId,
                message = message
            )
        )
    }

    companion object {
        private val TAG = AutoOpenDatabasesRunnable::class.java.name

        /**
         * Names that can be used in the "IfDevice" field
         */
        fun getDeviceNames(context: Context): Set<String> {
            return setOfNotNull(
                Build.MODEL,
                "${Build.MANUFACTURER} ${Build.MODEL}",
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1)
                    Settings.Global.getString(
                        context.contentResolver,
                        Settings.Global.DEVICE_NAME
                    )
                else null
            )
        }
    }
}
