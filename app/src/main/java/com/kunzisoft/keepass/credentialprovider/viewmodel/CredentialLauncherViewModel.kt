package com.kunzisoft.keepass.credentialprovider.viewmodel

import android.app.Activity.RESULT_CANCELED
import android.app.Activity.RESULT_OK
import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.activity.result.ActivityResult
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kunzisoft.keepass.credentialprovider.SpecialMode
import com.kunzisoft.keepass.credentialprovider.TypeMode
import com.kunzisoft.keepass.credentialprovider.passkey.data.AndroidPrivilegedApp
import com.kunzisoft.keepass.credentialprovider.passkey.util.PrivilegedAllowLists.addCustomPrivilegedApps
import com.kunzisoft.keepass.database.ContextualDatabase
import com.kunzisoft.keepass.database.OpenDatabases
import com.kunzisoft.keepass.database.containsDatabaseId
import com.kunzisoft.keepass.database.retrieveDatabaseId
import com.kunzisoft.keepass.model.RegisterInfo
import com.kunzisoft.keepass.model.SearchInfo
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

abstract class CredentialLauncherViewModel(application: Application): AndroidViewModel(application) {

    protected var mDatabase: ContextualDatabase? = null

    private var isResultLauncherRegistered: Boolean = false
    private var mSelectionResult: ActivityResult? = null
    protected val mCredentialUiState = MutableStateFlow<CredentialState>(CredentialState.Loading)
    val credentialUiState: StateFlow<CredentialState> = mCredentialUiState.asStateFlow()

    fun showError(error: Throwable) {
        Log.e(TAG, "Error on credential provider launch", error)
        mCredentialUiState.value = CredentialState.ShowError(error)
    }

    open fun onResult() {
        // No need to allow new Activity operation if finished
        // and prevent workflow bug if activity is relaunched
        // isResultLauncherRegistered = false
        mSelectionResult = null
    }

    fun setResult(intent: Intent, lockDatabase: Boolean = false) {
        // Remove the launcher register
        onResult()
        mCredentialUiState.value = CredentialState.SetActivityResult(
            lockDatabase = lockDatabase,
            resultCode = RESULT_OK,
            data = intent
        )
    }

    fun cancelResult(lockDatabase: Boolean = false) {
        onResult()
        mCredentialUiState.value = CredentialState.SetActivityResult(
            lockDatabase = lockDatabase,
            resultCode = RESULT_CANCELED
        )
    }

    fun onDatabaseRetrieved(database: ContextualDatabase) {
        mDatabase = database
        mSelectionResult?.let { selectionResult ->
            manageSelectionResult(database, selectionResult)
        }
    }

    fun manageSelectionResult(activityResult: ActivityResult) {
        // Waiting for the database if needed
        when (activityResult.resultCode) {
            RESULT_OK -> {
                mSelectionResult = activityResult
                mDatabase?.let { database ->
                    manageSelectionResult(database, activityResult)
                }
            }
            RESULT_CANCELED -> {
                cancelResult()
            }
        }
    }

    open fun manageSelectionResult(database: ContextualDatabase, activityResult: ActivityResult) {
        mSelectionResult = null
    }

    open fun manageRegistrationResult(activityResult: ActivityResult) {}

    open fun onExceptionOccurred(e: Throwable) {
        showError(e)
    }

    fun addCustomPrivilegedApp(
        intent: Intent,
        specialMode: SpecialMode,
        database: ContextualDatabase?,
        temptingApp: AndroidPrivilegedApp
    ) {
        viewModelScope.launch(CoroutineExceptionHandler { _, e ->
            onExceptionOccurred(e)
        }) {
            addCustomPrivilegedApps(
                context = getApplication(),
                privilegedApp = temptingApp
            )
            launchAction(
                intent = intent,
                specialMode = specialMode,
                database = database
            )
        }
    }

    open fun launchActionIfNeeded(
        intent: Intent,
        specialMode: SpecialMode,
        database: ContextualDatabase?
    ) {
        if (database != null) {
            onDatabaseRetrieved(database)
        }
        if (isResultLauncherRegistered.not()) {
            isResultLauncherRegistered = true
            viewModelScope.launch(CoroutineExceptionHandler { _, e ->
                onExceptionOccurred(e)
            }) {
                launchAction(intent, specialMode, database)
            }
        }
    }

    /**
     * Retrieve the database requested by the [intent] or by default the [database].
     * Never use another database if the one requested is closed.
     */
    protected fun retrieveRequestedDatabase(
        intent: Intent,
        database: ContextualDatabase?
    ): ContextualDatabase? {
        val databaseId = intent.retrieveDatabaseId() ?: return database
        return OpenDatabases[databaseId]
            ?: throw IOException("The requested database is closed")
    }

    protected fun isRequestedDatabaseClosed(intent: Intent): Boolean {
        return intent.containsDatabaseId() && OpenDatabases[intent.retrieveDatabaseId()] == null
    }

    /**
     * Launch the main action
     */
    protected abstract suspend fun launchAction(
        intent: Intent,
        specialMode: SpecialMode,
        database: ContextualDatabase?
    )

    sealed class CredentialState {
        object Loading : CredentialState()
        data class LaunchGroupActivityForSelection(
            val database: ContextualDatabase,
            val searchInfo: SearchInfo?,
            val typeMode: TypeMode
        ): CredentialState()
        data class LaunchGroupActivityForRegistration(
            val database: ContextualDatabase,
            val registerInfo: RegisterInfo?,
            val typeMode: TypeMode,
            // true if the user has already chosen the database
            val databaseSelected: Boolean = false
        ): CredentialState()
        data class LaunchFileDatabaseSelectActivityForSelection(
            val searchInfo: SearchInfo?,
            val typeMode: TypeMode
        ): CredentialState()
        data class LaunchFileDatabaseSelectActivityForRegistration(
            val registerInfo: RegisterInfo?,
            val typeMode: TypeMode
        ): CredentialState()
        data class SetActivityResult(
            val lockDatabase: Boolean,
            val resultCode: Int,
            val data: Intent? = null
        ): CredentialState()
        data class ShowError(
            val error: Throwable
        ): CredentialState()
    }

    companion object {
        private val TAG = CredentialLauncherViewModel::class.java.name
    }
}