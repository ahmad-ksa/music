package com.ahmadksa.music.ui

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ahmadksa.music.AppContainer
import com.ahmadksa.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Deletes files from storage itself, never into the system trash, then removes every trace of them from
 * playlists, favourites, history and lyrics. The user approves in a dialog that Android shows.
 */
@Composable
fun rememberDeleter(app: AppContainer): (Deletion) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deletedText = stringResource(R.string.deleted_forever)
    val failedText = stringResource(R.string.delete_failed)
    var pending by remember { mutableStateOf<Deletion?>(null) }

    fun finish(target: Deletion) {
        app.scope.launch {
            val gone = withContext(Dispatchers.IO) { !context.mediaExists(target.uri) }
            if (gone) {
                target.songId?.let {
                    app.player.removeSong(it)
                    app.user.forgetSong(it)
                }
                target.videoId?.let { app.user.forgetVideo(it) }
                app.media.refresh()
            }
            val text = if (gone) deletedText.format(formatSize(target.sizeBytes)) else failedText
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val target = pending
        pending = null
        if (target == null || result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        if (Build.VERSION.SDK_INT >= 30) {
            finish(target)
        } else {
            // Android 10 only grants access here; the app still has to delete the file.
            scope.launch {
                withContext(Dispatchers.IO) { context.contentResolver.delete(target.uri, null, null) }
                finish(target)
            }
        }
    }

    return { target ->
        if (Build.VERSION.SDK_INT >= 30) {
            pending = target
            val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(target.uri))
            launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } else {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { context.contentResolver.delete(target.uri, null, null) }
                    finish(target)
                } catch (e: RecoverableSecurityException) {
                    pending = target
                    launcher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                }
            }
        }
    }
}

private fun Context.mediaExists(uri: Uri): Boolean =
    contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.moveToFirst() } == true
