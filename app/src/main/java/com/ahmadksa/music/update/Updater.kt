package com.ahmadksa.music.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.ahmadksa.music.AppContainer
import com.ahmadksa.music.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

enum class UpdateError { NETWORK, FILE, SPACE, INSTALL }

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    /** Android has to be told once that this app may install packages. */
    data class NeedsPermission(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val fraction: Float) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class Failed(val info: UpdateInfo, val error: UpdateError) : UpdateState
}

/** Finds, downloads, verifies and installs new versions of the app. */
class Updater(private val context: Context, private val app: AppContainer) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null
    private val apk get() = File(context.cacheDir, "update/nagham.apk")

    /**
     * Looks for a newer version. A check the user did not ask for stays silent when there is none or no
     * connection; [onResult] receives true for "up to date" and false for "could not check".
     */
    fun check(onResult: (upToDate: Boolean) -> Unit = {}) {
        if (_state.value != UpdateState.Idle) return
        _state.value = UpdateState.Checking
        job = app.scope.launch {
            val info = try {
                UpdateInfo.parse(withContext(Dispatchers.IO) { readText(BuildConfig.UPDATE_URL) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.i(TAG, "Update check failed", e)
                _state.value = UpdateState.Idle
                onResult(false)
                return@launch
            }
            if (info.versionCode > BuildConfig.VERSION_CODE) {
                _state.value = UpdateState.Available(info)
            } else {
                _state.value = UpdateState.Idle
                withContext(Dispatchers.IO) { apk.delete() }
                onResult(true)
            }
        }
    }

    fun dismiss() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    fun start(info: UpdateInfo) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(info)
            return
        }
        job?.cancel()
        job = app.scope.launch {
            try {
                _state.value = UpdateState.Downloading(info, 0f)
                withContext(Dispatchers.IO) { download(info) }
                _state.value = UpdateState.Installing(info)
                withContext(Dispatchers.IO) { install() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                Log.w(TAG, "Update failed", e)
                _state.value = UpdateState.Failed(info, e.error)
            } catch (e: IOException) {
                Log.w(TAG, "Update failed", e)
                _state.value = UpdateState.Failed(info, UpdateError.NETWORK)
            }
        }
    }

    /** Continues by itself when the user comes back from the permission screen. */
    fun onResume() {
        val waiting = _state.value as? UpdateState.NeedsPermission ?: return
        if (context.packageManager.canRequestPackageInstalls()) start(waiting.info)
    }

    /** Called with the outcome that Android reports. Success is not seen here: the app is replaced. */
    fun onInstallFailed(status: Int, message: String?) {
        Log.w(TAG, "Install status $status: $message")
        val info = (_state.value as? UpdateState.Installing)?.info ?: return
        _state.value = when (status) {
            // The user chose Cancel in Android's own dialog.
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Available(info)
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateState.Failed(info, UpdateError.SPACE)
            else -> UpdateState.Failed(info, UpdateError.INSTALL)
        }
    }

    private suspend fun download(info: UpdateInfo) {
        val file = apk
        if (file.exists() && file.length() == info.sizeBytes && file.sha256() == info.sha256.lowercase()) {
            verify(file, info)
            return
        }
        file.parentFile?.mkdirs()
        // Android keeps its own copy while installing.
        if (context.cacheDir.usableSpace < info.sizeBytes * 3) throw UpdateException(UpdateError.SPACE)
        val connection = open(info.url)
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (done > info.sizeBytes) throw UpdateException(UpdateError.FILE)
                        _state.value = UpdateState.Downloading(info, done.toFloat() / info.sizeBytes)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        if (file.length() < info.sizeBytes) throw IOException("Connection ended early")
        if (file.sha256() != info.sha256.lowercase()) {
            file.delete()
            throw UpdateException(UpdateError.FILE)
        }
        verify(file, info)
    }

    /** Accepts only a newer build of this same app, signed with the same key. Android checks this again. */
    private fun verify(file: File, info: UpdateInfo) {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val new = pm.getPackageArchiveInfo(file.path, flags)
        val current = pm.getPackageInfo(context.packageName, flags)
        val valid = new != null && new.packageName == context.packageName &&
            new.longVersionCode == info.versionCode && new.longVersionCode > current.longVersionCode &&
            new.signers().isNotEmpty() && new.signers() == current.signers()
        if (!valid) {
            file.delete()
            throw UpdateException(UpdateError.FILE)
        }
    }

    private fun PackageInfo.signers(): Set<String> =
        signingInfo?.apkContentsSigners.orEmpty().mapTo(HashSet()) { it.toCharsString() }

    private suspend fun install() {
        val installer = context.packageManager.packageInstaller
        // Leftovers from an attempt that was interrupted.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Once Nagham installed itself a first time, Android 12 and later stop asking.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("nagham.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            // The app is about to be replaced, so the song and position are stored first.
            withContext(Dispatchers.Main) { app.player.shutDown() }
            val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(
                PendingIntent.getBroadcast(
                    context, id,
                    Intent(context, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_STATUS),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                ).intentSender,
            )
        }
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.useCaches = false
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException("HTTP $code")
        }
        return connection
    }

    private fun readText(url: String): String {
        val connection = open(url)
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private class UpdateException(val error: UpdateError) : Exception(error.name)

    private companion object {
        const val TAG = "Updater"
    }
}

fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
