package com.kunzisoft.keepass.utils

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.util.Log
import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.core.net.toUri
import com.kunzisoft.encrypt.Signature.getAllFingerprints
import com.kunzisoft.encrypt.Signature.getApplicationFingerprints
import com.kunzisoft.keepass.BuildConfig
import com.kunzisoft.keepass.R
import com.kunzisoft.keepass.credentialprovider.passkey.data.AndroidPrivilegedApp
import com.kunzisoft.keepass.credentialprovider.passkey.util.PrivilegedAllowLists.retrieveAllPrivilegedApps
import com.kunzisoft.keepass.database.crypto.kdf.KdfLimits
import com.kunzisoft.keepass.database.crypto.kdf.Limits
import com.kunzisoft.keepass.education.Education
import com.kunzisoft.keepass.model.AndroidOrigin
import com.kunzisoft.keepass.model.AppOrigin
import com.kunzisoft.keepass.model.SearchInfo
import com.kunzisoft.keepass.settings.PreferencesUtil
import com.kunzisoft.keepass.utils.UriUtil.openUrl
import java.security.SecureRandom
import kotlin.math.min

object AppUtil {

    private val secureRandom = SecureRandom()

    fun randomRequestCode(): Int {
        return secureRandom.nextInt(Int.MAX_VALUE)
    }

    fun Context.isExternalAppInstalled(packageName: String, showError: Boolean = true): Boolean {
        try {
            this.applicationContext.packageManager.getPackageInfoCompat(
                packageName,
                PackageManager.GET_ACTIVITIES
            )
            Education.setEducationScreenReclickedPerformed(this)
            return true
        } catch (e: Exception) {
            if (showError)
                Log.e(AppUtil::class.simpleName, "App not accessible", e)
        }
        return false
    }

    fun Context.openExternalApp(packageName: String, sourcesURL: String? = null) {
        var launchIntent: Intent? = null
        try {
            launchIntent = this.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } catch (_: Exception) { }
        try {
            if (launchIntent == null) {
                this.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .setData(
                            if (sourcesURL != null
                                && !BuildConfig.CLOSED_STORE
                            ) {
                                sourcesURL
                            } else {
                                this.getString(
                                    if (BuildConfig.CLOSED_STORE)
                                        R.string.play_store_url
                                    else
                                        R.string.f_droid_url,
                                    packageName
                                )
                            }.toUri()
                        )
                )
            } else {
                this.startActivity(launchIntent)
            }
        } catch (e: Exception) {
            Log.e(AppUtil::class.simpleName, "App cannot be open", e)
        }
    }

    /**
     * Opens the contribution link
     */
    fun Context.openContributionLink() {
        if (BuildConfig.CLOSED_STORE) {
            openExternalApp(getString(R.string.keepro_app_id))
        } else {
            openUrl(R.string.contribution_url)
        }
    }

    fun Context.isKeeProAppInstalled(): Boolean = isExternalAppInstalled(
        this.getString(R.string.keepro_app_id), false)

    fun Context.isContributingUser(): Boolean {
        return (Education.isEducationScreenReclickedPerformed(this)
                || isKeeProAppInstalled())
    }

    val Activity.isExported: Boolean
        get() = try {
            val activityInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getActivityInfo(
                    componentName,
                    PackageManager.ComponentInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getActivityInfo(componentName, 0)
            }
            activityInfo.exported
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    fun Context.getInstalledBrowsersWithSignatures(
        withCredentialServices: Boolean = true
    ): List<AndroidPrivilegedApp> {
        val packageManager = packageManager
        val browserList = mutableListOf<AndroidPrivilegedApp>()

        // Create a generic web intent
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = getString(R.string.homepage_url).toUri()

        // Query for apps that can handle this intent
        val resolveInfoList: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

        val processedPackageNames = mutableSetOf<String>()
        for (resolveInfo in resolveInfoList) {
            val packageName = resolveInfo.activityInfo.packageName
            if (packageName != null && !processedPackageNames.contains(packageName)) {
                buildAndroidPrivilegedApp(packageManager, packageName)?.let { privilegedApp ->
                    browserList.add(privilegedApp)
                    processedPackageNames.add(packageName)
                }
            }
        }

        // Add the credentials services if needed
        if (withCredentialServices) {
            val gServices = BuildConfig.GOOGLE_PLAY_SERVICES_PACKAGE
            buildAndroidPrivilegedApp(packageManager, gServices)?.let { privilegedApp ->
                browserList.add(privilegedApp)
                processedPackageNames.add(gServices)
            }
            val credServices = BuildConfig.CREDENTIAL_MANAGER_SERVICES_PACKAGE
            buildAndroidPrivilegedApp(packageManager, credServices)?.let { privilegedApp ->
                browserList.add(privilegedApp)
                processedPackageNames.add(credServices)
            }
        }

        return browserList.distinctBy { it.packageName } // Ensure uniqueness just in case
    }

    fun Context.isInstalledBrowser(packageName: String): Boolean {
        return getInstalledBrowsersWithSignatures().any {
            it.packageName == packageName
        }
    }

    private fun PackageManager.retrievePackageInfo(
        packageName: String
    ): PackageInfo {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        return getPackageInfo(packageName, flags)
    }

    /**
     * Resolves the user-facing application label for [packageName], or null if unavailable.
     */
    fun resolveAppName(
        packageManager: PackageManager,
        packageName: String,
        applicationInfo: ApplicationInfo? = null
    ): String? {
        return try {
            val info = applicationInfo ?: packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Builds an [AndroidPrivilegedApp] object for a given package name with signature fingerprints.
     * @param packageManager The package manager.
     * @param packageName The package name of the application.
     * @return The [AndroidPrivilegedApp], or null if an error occurs.
     */
    fun buildAndroidPrivilegedApp(
        packageManager: PackageManager,
        packageName: String
    ): AndroidPrivilegedApp? {
        return try {
            val packageInfo = packageManager.retrievePackageInfo(packageName)
            val signatureFingerprints = packageInfo.getAllFingerprints()
            signatureFingerprints?.let {
                AndroidPrivilegedApp(
                    packageName = packageName,
                    fingerprints = signatureFingerprints,
                    appName = resolveAppName(packageManager, packageName, packageInfo.applicationInfo)
                )
            }
        } catch (e: Exception) {
            Log.e(AppUtil::class.simpleName, "Error processing package: $packageName", e)
            null
        }
    }

    /**
     * Retrieves the [AppOrigin] for a given package name.
     * @param packageName The package name to retrieve the origin for.
     * @return The [AppOrigin] for the package, or null if the package is not found or an error occurs.
     */
    private fun Context.getAppOrigin(
        packageName: String,
        isBrowser: Boolean
    ): AppOrigin? {
        // WARNING Currently, an app that is not browser-based is considered safe
        // because signature verification is performed on-the-fly.
        if (isBrowser)
            return null
        return try {
            val packageManager = packageManager
            val packageInfo = packageManager.retrievePackageInfo(packageName)
            val fingerprint = packageInfo.getApplicationFingerprints()
            AppOrigin(verified = true).apply {
                addAndroidOrigin(
                    AndroidOrigin(
                        packageName = packageName,
                        fingerprint = fingerprint
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("AppUtil", "Error getting AppOrigin for package: $packageName", e)
            null
        }
    }

    /**
     * Builder to construct new SearchInfo with proper app origin.
     * @param applicationId The application that request the search.
     * @param webDomain URL requested by a browser.
     * @param webScheme Scheme of the URL (optional).
     * @param manualSelection Force a manual selection even if entries are recognized.
     */
    fun Context.buildSearchInfo(
        applicationId: String?,
        webDomain: String?,
        webScheme: String? = null,
        manualSelection: Boolean? = null
    ): SearchInfo {
        return SearchInfo().apply {
            this.applicationId = applicationId
            this.applicationId?.let { pkg ->
                // Important part to get the signature if not a browser
                this.appOrigin = getAppOrigin(
                    packageName = pkg,
                    isBrowser = webDomain != null
                )
            }
            this.webDomain = webDomain
            webScheme?.let {
                this.webScheme = it
            }
            manualSelection?.let {
                this.manualSelection = it
            }
        }
    }

    /**
     * Indicates whether the [element] is allowed according to the [blockList]
     */
    fun isElementAllowed(element: String?, blockList: Set<String>?): Boolean {
        element?.let { elementNotNull ->
            if (blockList?.any { blocked ->
                    elementNotNull.contains(blocked)
                } == true
            ) {
                return false
            }
        }
        return true
    }

    /**
     * Create a new SearchInfo according to the browser package and blocklists
     * [allowBrowser] is used to allow browser applicationId without domain
     * @param context Context to retrieve blocklists
     */
    fun SearchInfo.withoutBrowserOrAppBlocked(
        context: Context,
        allowBrowser: Boolean = false
    ): SearchInfo? {
        val searchInfo = SearchInfo(this)
        val applicationId = searchInfo.applicationId

        // Block applicationId
        if (!isElementAllowed(
                applicationId,
                PreferencesUtil.applicationIdBlocklist(context))) {
            searchInfo.applicationId = null
            searchInfo.webDomain = null
        }
        // Block WebDomain
        if (!isElementAllowed(
                searchInfo.webDomain,
                PreferencesUtil.webDomainBlocklist(context))) {
            searchInfo.webDomain = null
        }
        // Block web browser applicationId
        if (!allowBrowser) {
            val isBrowserApplicationId =
                applicationId?.let { context.isInstalledBrowser(it) } ?: false
            if (isBrowserApplicationId && !searchInfo.isDomainSearch) {
                searchInfo.applicationId = null
                searchInfo.webDomain = null
            }
        }

        return if (searchInfo.applicationId == null && searchInfo.webDomain == null) null
        else searchInfo
    }

    /**
     * Checks whether an action invocation originates from a safe internal package in the same
     * application with a matching signature.
     * @param callingPackage The package that request the action.
     * @return True if the calling package is the application itself and signatures match, false otherwise.
     */
    private fun Context.isPotentialSafeInternalCall(
        callingPackage: String?
    ): Boolean {
        val appPackage = applicationContext.packageName
        return callingPackage != null && callingPackage == appPackage && try {
            val packageManager = applicationContext.packageManager
            val ourPackageInfo = packageManager.retrievePackageInfo(appPackage)
            val callingPackageInfo = packageManager.retrievePackageInfo(callingPackage)
            val ourSignatures = ourPackageInfo.getAllFingerprints()
            val callingSignatures = callingPackageInfo.getAllFingerprints()
            ourSignatures.isNullOrEmpty()
                    || callingSignatures.isNullOrEmpty()
                    || ourSignatures.intersect(callingSignatures).isNotEmpty()
        } catch (e: Exception) {
            Log.e("EntrySelectionHelper", "Error verifying calling package signature", e)
            false
        }
    }

    /**
     * Checks whether an action invocation originates from a safe caller matching
     * known privileged app allowlists.
     * @param callingPackage The package that request the action.
     * @return True if the caller is a verified privileged app, false otherwise.
     */
    private fun Context.isPotentialSafePrivilegedCall(
        callingPackage: String?
    ): Boolean {
        return if (callingPackage != null) {
            val callerPrivilegedApp = buildAndroidPrivilegedApp(
                applicationContext.packageManager,
                callingPackage
            )
            retrieveAllPrivilegedApps(applicationContext).any {
                it.packageName == callerPrivilegedApp?.packageName
                        && it.fingerprints.containsAll(callerPrivilegedApp.fingerprints)
            }
        } else false
    }

    /**
     * Checks whether an action invocation originates from a safe caller.
     * WARNING Currently, an app that is not browser-based is considered safe
     * because signature verification is performed on-the-fly.
     * @param callingPackage The package that request the action.
     * @return True if it's not a browser or if the browser is a verified privileged app, false otherwise.
     */
    private fun Context.isPotentialSafeCall(
        callingPackage: String?,
        isBrowser: Boolean
    ): Boolean {
        return isPotentialSafeInternalCall(
            callingPackage = callingPackage
        ) || !isBrowser || isPotentialSafePrivilegedCall(
            callingPackage = callingPackage
        )
    }

    /**
     * Checks whether an action invocation originates from a safe caller.
     * WARNING Currently, an app that is not browser-based and not in the blocklist
     * is considered safe because signature verification is performed on-the-fly.
     * @param searchInfo The searchInfo that request the action.
     * @return True if it's not a browser or if the browser is a verified privileged app, false otherwise.
     */
    fun Context.isSafeCall(searchInfo: SearchInfo?): Boolean {
        val applicationId = searchInfo?.applicationId
        return applicationId != null
                && isPotentialSafeCall(
                    callingPackage = applicationId,
                    isBrowser = searchInfo.webDomain != null
                )
                && isElementAllowed(
            applicationId,
            PreferencesUtil.applicationIdBlocklist(this)
                )
                && isElementAllowed(
            searchInfo.webDomain,
            PreferencesUtil.webDomainBlocklist(this)
                )
    }

    /**
     * Checks if the call is safe for a Web action
     */
    fun Context.isSafeWebCall(searchInfo: SearchInfo?): Boolean {
        return searchInfo?.webDomain != null && isSafeCall(searchInfo)
    }

    /**
     * Checks whether an activity invocation is trusted, either as an internal activity or a trusted caller.
     * @return True if trusted, false otherwise.
     */
    fun Activity.isTrusted(): Boolean {
        return isPotentialSafeInternalCall(
            callingPackage = callingPackage
        )
    }

    /**
     * Set the screenshot mode for the window
     * @param window The window to set the screenshot mode for
     * @param isEnabled True if the screenshot mode is enabled
     */
    fun setScreenshotMode(window: Window?, isEnabled: Boolean) {
        window?.let {
            if (isEnabled) {
                it.clearFlags(FLAG_SECURE)
            } else {
                it.setFlags(FLAG_SECURE, FLAG_SECURE)
            }
        }
    }

    /**
     * Get a safe memory limit for the device in bytes.
     * The limit is calculated based on available RAM and a ratio.
     *
     * @param maxMemory Optional manual maximum memory limit.
     * @param maxRatio Ratio of available RAM to allow (0.0 to 1.0).
     * @return Safe memory limit in bytes.
     */
    fun Context.getSafeMemoryLimit(
        maxMemory: ULong? = null,
        maxRatio: Float = 1.0f,
    ): ULong {
        val memoryInfo = ActivityManager.MemoryInfo()
        (applicationContext.getSystemService(Context.ACTIVITY_SERVICE)
                as? ActivityManager)?.getMemoryInfo(memoryInfo)
        val availableMemory = memoryInfo.availMem
        // Limit KDF by ratio of available RAM to avoid OOM
        val deviceSafeLimit = (availableMemory * maxRatio.coerceIn(0.0f, 1.0f)).toULong()
        if (maxMemory == null)
            return deviceSafeLimit
        return min(maxMemory, deviceSafeLimit)
    }

    /**
     * Get a safe memory limit for the device in bytes based on an operation type.
     *
     * @param type The type of operation requiring memory (KDF, BINARY, etc.).
     * @return Safe memory limit in bytes.
     */
    fun Context.getSafeMemoryLimit(type: Limits.LimitOperationType): ULong {
        return applicationContext.getSafeMemoryLimit(type.maxMemory, type.ratioAvailableMemory)
    }

    /**
     * Get a safe parallelism limit based on available processors.
     *
     * @return Number of available processors.
     */
    fun getSafeParallelismLimit(): Long {
        return Runtime.getRuntime().availableProcessors().toLong()
    }

    /**
     * Determine if a memory allocation for a binary element is safe given current resources.
     *
     * @param memoryWanted Memory wanted in bytes.
     * @param maxMemory Manual memory limit.
     * @param maxRatio Ratio of memory deemed secure to the device's available memory.
     * @return true if memory can be allocated in RAM, false otherwise.
     */
    fun Context.isMemorySufficient(
        memoryWanted: ULong,
        maxMemory: ULong,
        maxRatio: Float = 0.5f,
    ): Boolean {
        if (memoryWanted > maxMemory)
            return false
        return memoryWanted <= applicationContext.getSafeMemoryLimit(maxMemory, maxRatio)
    }

    /**
     * Determine if a memory allocation for a binary element is safe given an operation type.
     *
     * @param memoryWanted Memory wanted in bytes.
     * @param operationType The type of operation requiring memory.
     * @return true if memory can be allocated in RAM, false otherwise.
     */
    fun Context.isMemorySufficient(
        memoryWanted: ULong,
        operationType: Limits.LimitOperationType,
    ): Boolean {
        return applicationContext.isMemorySufficient(
            memoryWanted,
            maxMemory = operationType.maxMemory,
            maxRatio = operationType.ratioAvailableMemory
        )
    }

    /**
     * Get hardware and resource limits for Key Derivation Function (KDF) operations.
     *
     * @return A [KdfLimits] object containing safe memory and parallelism values.
     */
    fun Context.getKdfLimits(): KdfLimits {
        return KdfLimits(
            memory = applicationContext.getSafeMemoryLimit(Limits.LimitOperationType.KDF),
            parallelism = getSafeParallelismLimit()
        )
    }

    /**
     * Get fresh local resource limits for memory operations.
     *
     * @return A [Limits] object containing memory check function and parallelism limit.
     */
    fun Context.getLimits(): Limits {
        return Limits(
            isMemorySufficient = { memoryWanted, type ->
                applicationContext.isMemorySufficient(memoryWanted, type)
            },
            parallelism = getSafeParallelismLimit()
        )
    }
}