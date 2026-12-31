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
package com.kunzisoft.keepass.tasks

import android.content.ComponentName
import android.content.Context.BIND_ABOVE_CLIENT
import android.content.Context.BIND_NOT_FOREGROUND
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import androidx.fragment.app.FragmentActivity
import com.kunzisoft.keepass.database.addDatabaseId
import com.kunzisoft.keepass.database.element.Attachment
import com.kunzisoft.keepass.model.AttachmentState
import com.kunzisoft.keepass.model.EntryAttachmentState
import com.kunzisoft.keepass.services.AttachmentFileNotificationService
import com.kunzisoft.keepass.services.AttachmentFileNotificationService.Companion.ACTION_ATTACHMENT_FILE_START_DOWNLOAD
import com.kunzisoft.keepass.services.AttachmentFileNotificationService.Companion.ACTION_ATTACHMENT_FILE_START_UPLOAD
import com.kunzisoft.keepass.services.AttachmentFileNotificationService.Companion.ACTION_ATTACHMENT_FILE_STOP_UPLOAD
import com.kunzisoft.keepass.services.AttachmentFileNotificationService.Companion.ACTION_ATTACHMENT_REMOVE
import java.util.UUID

class AttachmentFileBinderManager {

    var onActionTaskListener: AttachmentFileNotificationService.ActionTaskListener? = null

    private var mBinder: AttachmentFileNotificationService.ActionTaskBinder? = null

    private var mServiceConnection: ServiceConnection? = null

    private val mActionTaskListener = object: AttachmentFileNotificationService.ActionTaskListener {
        override fun onAttachmentAction(fileUri: Uri, entryAttachmentState: EntryAttachmentState) {
            onActionTaskListener?.let {
                it.onAttachmentAction(fileUri, entryAttachmentState)
                when (entryAttachmentState.downloadState) {
                    AttachmentState.COMPLETE,
                    AttachmentState.ERROR -> {
                        // Finish the action when capture by activity
                        consumeAttachmentAction(entryAttachmentState)
                    }
                    else -> {}
                }
            }
        }
    }

    private fun intentService(activity: FragmentActivity): Intent {
        return Intent(activity, AttachmentFileNotificationService::class.java)
    }

    @Synchronized
    fun registerProgressTask(
        activity: FragmentActivity
    ) {
        // Check if a service is currently running else do nothing
        if (mServiceConnection == null) {
            mServiceConnection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, serviceBinder: IBinder?) {
                    mBinder = (serviceBinder as AttachmentFileNotificationService.ActionTaskBinder).apply {
                        addActionTaskListener(mActionTaskListener)
                    }
                    mBinder?.getService()?.checkCurrentAttachmentProgress()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    mBinder?.removeActionTaskListener(mActionTaskListener)
                    mBinder = null
                }
            }
        }

        mServiceConnection?.let {
            activity.bindService(intentService(activity), it, BIND_NOT_FOREGROUND or BIND_ABOVE_CLIENT)
        }
    }

    @Synchronized
    fun unregisterProgressTask(
        activity: FragmentActivity
    ) {
        onActionTaskListener = null

        mBinder?.removeActionTaskListener(mActionTaskListener)
        mBinder = null

        mServiceConnection?.let {
            activity.unbindService(it)
        }
        mServiceConnection = null
    }

    @Synchronized
    fun consumeAttachmentAction(
        attachment: EntryAttachmentState
    ) {
        mBinder?.getService()?.removeAttachmentAction(attachment)
    }

    @Synchronized
    private fun start(
        activity: FragmentActivity,
        bundle: Bundle? = null,
        actionTask: String
    ) {
        val intent = intentService(activity)
        if (bundle != null)
            intent.putExtras(bundle)
        intent.action = actionTask
        activity.startService(intent)
    }

    fun startUploadAttachment(
        activity: FragmentActivity,
        uploadFileUri: Uri,
        attachment: Attachment,
        databaseId: UUID?
    ) {
        start(
            activity = activity,
            bundle = Bundle().apply {
                addDatabaseId(databaseId)
                putParcelable(AttachmentFileNotificationService.FILE_URI_KEY, uploadFileUri)
                putParcelable(AttachmentFileNotificationService.ATTACHMENT_KEY, attachment)
            },
            actionTask = ACTION_ATTACHMENT_FILE_START_UPLOAD
        )
    }

    fun stopUploadAllAttachments(
        activity: FragmentActivity
    ) {
        start(
            activity = activity,
            actionTask = ACTION_ATTACHMENT_FILE_STOP_UPLOAD
        )
    }

    fun startDownloadAttachment(
        activity: FragmentActivity,
        downloadFileUri: Uri,
        attachment: Attachment,
        databaseId: UUID?
    ) {
        start(
            activity = activity,
            bundle = Bundle().apply {
                addDatabaseId(databaseId)
                putParcelable(AttachmentFileNotificationService.FILE_URI_KEY, downloadFileUri)
                putParcelable(AttachmentFileNotificationService.ATTACHMENT_KEY, attachment)
            },
            actionTask = ACTION_ATTACHMENT_FILE_START_DOWNLOAD
        )
    }

    fun removeBinaryAttachment(
        activity: FragmentActivity,
        attachment: Attachment
    ) {
        start(
            activity = activity,
            bundle = Bundle().apply {
                putParcelable(AttachmentFileNotificationService.ATTACHMENT_KEY, attachment)
            },
            actionTask = ACTION_ATTACHMENT_REMOVE
        )
    }
}