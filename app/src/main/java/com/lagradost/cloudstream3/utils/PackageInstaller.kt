package com.lagradost.cloudstream3.utils

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import android.widget.Toast
import com.lagradost.cloudstream3.CloudStreamApp.Companion.context
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.services.PackageInstallerService
import com.lagradost.cloudstream3.utils.Coroutines.main
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

const val INSTALL_ACTION = "ApkInstaller.INSTALL_ACTION"

class ApkInstaller(private val service: PackageInstallerService) {

    companion object {
        private val delayedInstallerLock = Any()

        /**
         * Used for postponed installations
         **/
        @Volatile
        var delayedInstaller: DelayedInstaller? = null
            private set
        private const val TAG = "ApkInstaller"

        internal fun replaceDelayedInstaller(newInstaller: DelayedInstaller) {
            val previous = synchronized(delayedInstallerLock) {
                val old = delayedInstaller
                delayedInstaller = newInstaller
                old
            }
            previous?.discard()
        }

        internal fun clearDelayedInstallerIfSame(target: DelayedInstaller) {
            synchronized(delayedInstallerLock) {
                if (delayedInstaller === target) {
                    delayedInstaller = null
                }
            }
        }

        internal fun computeDownloadProgress(bytesRead: Long, totalSize: Long): Float? {
            if (totalSize <= 0L) return null
            return (bytesRead.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f)
        }
    }

    class DelayedInstaller(
        private val session: PackageInstaller.Session,
        private val intent: IntentSender
    ) {
        private val consumed = AtomicBoolean(false)

        fun startInstallation(): Boolean {
            if (!consumed.compareAndSet(false, true)) return false
            clearDelayedInstallerIfSame(this)
            return try {
                session.commit(intent)
                true
            } catch (e: Exception) {
                logError(e)
                safe { session.abandon() }
                false
            } finally {
                safe { session.close() }
            }
        }

        internal fun discard() {
            if (!consumed.compareAndSet(false, true)) return
            clearDelayedInstallerIfSame(this)
            safe { session.abandon() }
            safe { session.close() }
        }
    }

    private val isReceiverRegistered = AtomicBoolean(false)
    private val packageInstaller = service.packageManager.packageInstaller

    enum class InstallProgressStatus {
        Preparing,
        Downloading,
        Installing,
        Failed,
    }

    private val installActionReceiver = object : BroadcastReceiver() {
        @SuppressLint("UnsafeIntentLaunch")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(
                PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE
            )) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val userAction = intent.getSafeParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    userAction?.let {
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(it)
                    }
                }
            }
        }
    }

    fun installApk(
        context: Context,
        inputStream: InputStream,
        size: Long,
        installProgress: (bytesRead: Int) -> Unit,
        installProgressStatus: (InstallProgressStatus) -> Unit
    ) {
        installProgressStatus.invoke(InstallProgressStatus.Preparing)
        var activeSession: Int? = null
        var session: PackageInstaller.Session? = null

        try {
            val installParams =
                PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                installParams.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (size > 0L) {
                installParams.setSize(size)
            }

            activeSession = packageInstaller.createSession(installParams)
            val openedSession = packageInstaller.openSession(activeSession)
            session = openedSession
            installProgressStatus.invoke(InstallProgressStatus.Downloading)

            openedSession.openWrite(context.packageName, 0, size.takeIf { it > 0L } ?: -1L)
                .use { outputStream ->
                    val buffer = ByteArray(4 * 1024)
                    var bytesRead = inputStream.read(buffer)

                    while (bytesRead >= 0) {
                        outputStream.write(buffer, 0, bytesRead)
                        if (bytesRead > 0) {
                            installProgress.invoke(bytesRead)
                        }
                        bytesRead = inputStream.read(buffer)
                    }

                    openedSession.fsync(outputStream)
                }

            // Package-scoped broadcast intent so Android 14+ delivers to our dynamic receiver,
            // and FLAG_MUTABLE on API 31+ so PackageInstaller.Session.commit() can fill in EXTRA_STATUS/EXTRA_INTENT.
            val installIntent = Intent(INSTALL_ACTION).setPackage(service.packageName)

            val installFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

            val intentSender = PendingIntent.getBroadcast(
                service, activeSession, installIntent, installFlags
            ).intentSender

            // Use delayed installations on android 13 and only if "allow from unknown sources" is enabled
            // if the app lacks installation permission it cannot ask for the permission when it's closed.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                context.packageManager.canRequestPackageInstalls()
            ) {
                // Save for later installation since it's more jarring to have the app exit abruptly
                replaceDelayedInstaller(DelayedInstaller(openedSession, intentSender))
                session = null
                activeSession = null
                main {
                    // Use real toast since it should show even if app is exited
                    Toast.makeText(context, R.string.delayed_update_notice, Toast.LENGTH_LONG)
                        .show()
                }
            } else {
                installProgressStatus.invoke(InstallProgressStatus.Installing)
                openedSession.commit(intentSender)
                activeSession = null
                session = null
                safe { openedSession.close() }
            }
        } catch (e: Exception) {
            logError(e)

            unregisterInstallActionReceiver()
            safe { session?.close() }
            installProgressStatus.invoke(InstallProgressStatus.Failed)

            activeSession?.let { sessionId ->
                safe { packageInstaller.abandonSession(sessionId) }
            }
        }
    }

    init {
        // Might be dangerous
        registerInstallActionReceiver()
    }

    private fun registerInstallActionReceiver() {
        if (isReceiverRegistered.compareAndSet(false, true)) {
            val intentFilter = IntentFilter().apply {
                addAction(INSTALL_ACTION)
            }
            Log.d(TAG, "Registering install action event receiver")
            try {
                service.applicationContext.registerBroadcastReceiver(installActionReceiver, intentFilter)
            } catch (e: Exception) {
                isReceiverRegistered.set(false)
                throw e
            }
        }
    }

    fun unregisterInstallActionReceiver() {
        if (isReceiverRegistered.compareAndSet(true, false)) {
            Log.d(TAG, "Unregistering install action event receiver")
            try {
                service.applicationContext.unregisterReceiver(installActionReceiver)
            } catch (e: Exception) {
                logError(e)
            }
        }
    }
}
