package dev.kalebjs.speakr.recorder.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** How the PackageInstaller commit ended (the actual install is asynchronous). */
sealed interface InstallStatus {
    /** The package was installed (user confirmed the system dialog). */
    data object Success : InstallStatus

    /** Pending user action, user cancelled, or the install failed. */
    data object Finished : InstallStatus
}

/** Result of starting the download/install flow. */
sealed interface InstallResult {
    /** Commit accepted; the system confirm dialog / install is in progress. */
    data object Started : InstallResult

    /** Android blocked the install for unknown sources. */
    data object UnknownSource : InstallResult

    data object Failed : InstallResult
}

/**
 * Downloads the release APK and hands it to PackageInstaller. Also owns the
 * status broadcast that reports the user-confirmed result back to [SelfUpdate].
 */
class Installer(private val context: Context, private val client: OkHttpClient) {

    private val installClient = client.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private var statusReceiver: BroadcastReceiver? = null

    suspend fun downloadAndInstall(info: UpdateInfo, onProgress: (Int) -> Unit): InstallResult =
        withContext(Dispatchers.IO) {
            val apk = download(info.apkUrl, onProgress) ?: return@withContext InstallResult.Failed
            try {
                install(apk)
                InstallResult.Started
            } catch (e: SecurityException) {
                // Unknown-sources restriction: this app needs "Install unknown
                // apps" enabled before the system will show the confirm dialog.
                Log.i(TAG, "install blocked: ${e.message}")
                InstallResult.UnknownSource
            } catch (e: Exception) {
                Log.i(TAG, "install skipped: ${e.message}")
                InstallResult.Failed
            }
        }

    /** OkHttp streaming download with progress. */
    private fun download(url: String, onProgress: (Int) -> Unit): File? = try {
        val req = Request.Builder().url(url).build()
        installClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val src = resp.body ?: return null
            val total = src.contentLength()
            val out = File(context.cacheDir, SESSION_APK_NAME)
            var read = 0L
            src.byteStream().use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        output.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            onProgress(((read * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            out
        }
    } catch (e: Exception) {
        Log.i(TAG, "download skipped: ${e.message}")
        null
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val sessionId = installer.createSession(
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL),
        )
        val session = installer.openSession(sessionId)
        try {
            session.use { s ->
                apk.inputStream().use { input ->
                    val out = s.openWrite(SESSION_APK_NAME, 0, apk.length())
                    try {
                        input.copyTo(out)
                        s.fsync(out)
                    } finally {
                        out.close()
                    }
                }
                val intent = Intent(INSTALL_ACTION).setPackage(context.packageName)
                var flags = PendingIntent.FLAG_UPDATE_CURRENT
                if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
                val pi = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                // Commit with the IntentSender: unknown-source blocks surface
                // here, the confirm dialog opens otherwise.
                s.commit(pi.intentSender)
            }
        } catch (e: Exception) {
            try {
                installer.abandonSession(sessionId)
            } catch (_: Exception) {
            }
            throw e
        } finally {
            apk.delete()
        }
    }

    /**
     * Registers the broadcast receiver that receives PackageInstaller commit
     * results. Call from MainActivity.onCreate; unregister on destroy.
     */
    fun registerStatusReceiver(activity: android.app.Activity, onStatus: (InstallStatus) -> Unit) {
        if (statusReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            @SuppressLint("UnsafeIntentLaunch") // Sender is the system PackageInstaller.
            override fun onReceive(context: Context, intent: Intent) {
                val status = intent.getIntExtra(
                    PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE,
                )
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                // Unstash the confirm-dialog launcher intent when present.
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION && confirm != null) {
                    onStatus(InstallStatus.Finished)
                    try {
                        context.startActivity(confirm)
                    } catch (e: Exception) {
                        Log.i(TAG, "confirm dialog skipped: ${e.message}")
                    }
                } else {
                    when (status) {
                        PackageInstaller.STATUS_SUCCESS -> {
                            Log.i(TAG, "install success")
                            onStatus(InstallStatus.Success)
                        }
                        else -> {
                            Log.i(TAG, "install failed: $status ${msg ?: ""}")
                            onStatus(InstallStatus.Finished)
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(INSTALL_ACTION)
        ContextCompat.registerReceiver(
            activity,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        statusReceiver = receiver
    }

    fun unregisterStatusReceiver(activity: android.app.Activity) {
        statusReceiver?.let {
            try {
                activity.unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        statusReceiver = null
    }

    private companion object {
        const val TAG = "SelfUpdate"
        const val INSTALL_ACTION = "dev.kalebjs.speakr.recorder.INSTALL_STATUS"
        const val SESSION_APK_NAME = "speakr_update.apk"
    }
}
