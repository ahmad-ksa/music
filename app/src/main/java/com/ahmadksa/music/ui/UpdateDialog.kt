package com.ahmadksa.music.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.update.UpdateError
import com.ahmadksa.music.update.UpdateState
import com.ahmadksa.music.update.Updater

@Composable
fun UpdateDialog(updater: Updater) {
    val context = LocalContext.current
    val state by updater.state.collectAsStateWithLifecycle()
    val language = LocalConfiguration.current.locales[0].language
    when (val current = state) {
        UpdateState.Idle, UpdateState.Checking -> Unit
        is UpdateState.Available -> Frame(
            Icons.Rounded.SystemUpdate, stringResource(R.string.update_title),
            onClose = updater::dismiss,
            confirm = stringResource(R.string.update_now),
            onConfirm = { updater.start(current.info) },
            cancel = stringResource(R.string.update_later),
        ) {
            Text(
                stringResource(
                    R.string.update_version,
                    current.info.versionName.leftToRight(),
                    formatSize(current.info.sizeBytes),
                ),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            current.info.notesFor(language).forEach { note ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•")
                    Text(note)
                }
            }
        }
        is UpdateState.NeedsPermission -> Frame(
            Icons.Rounded.Security, stringResource(R.string.update_permission_title),
            onClose = updater::dismiss,
            confirm = stringResource(R.string.permission_settings),
            onConfirm = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)),
                )
            },
            cancel = stringResource(R.string.update_later),
        ) { Text(stringResource(R.string.update_permission_body)) }
        is UpdateState.Downloading -> Frame(
            Icons.Rounded.SystemUpdate, stringResource(R.string.update_downloading),
            onClose = updater::dismiss,
            cancel = stringResource(R.string.cancel),
        ) {
            LinearWavyProgressIndicator(progress = { current.fraction }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text(
                "${(current.fraction * 100).toInt()}%".leftToRight(),
                style = MaterialTheme.typography.titleMediumEmphasized.copy(fontFeatureSettings = "tnum"),
            )
        }
        is UpdateState.Installing -> Frame(Icons.Rounded.SystemUpdate, stringResource(R.string.update_title), onClose = null) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text(stringResource(R.string.update_installing))
        }
        is UpdateState.Failed -> Frame(
            Icons.Rounded.ErrorOutline, stringResource(R.string.update_failed_title),
            onClose = updater::dismiss,
            confirm = stringResource(R.string.try_again),
            onConfirm = { updater.start(current.info) },
            cancel = stringResource(R.string.update_later),
        ) {
            Text(
                stringResource(
                    when (current.error) {
                        UpdateError.NETWORK -> R.string.update_failed_network
                        UpdateError.FILE -> R.string.update_failed_file
                        UpdateError.SPACE -> R.string.update_failed_space
                        UpdateError.INSTALL -> R.string.update_failed_install
                    },
                ),
            )
        }
    }
}

/** @param onClose null while nothing can be cancelled any more. */
@Composable
private fun Frame(
    icon: ImageVector,
    title: String,
    onClose: (() -> Unit)?,
    confirm: String? = null,
    onConfirm: () -> Unit = {},
    cancel: String? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onClose?.invoke() },
        // A stray tap outside must not throw away a running download.
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = onClose != null),
        icon = { Icon(icon, null) },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        },
        confirmButton = {
            if (confirm != null) Button(onClick = onConfirm, shapes = ButtonDefaults.shapes()) { Text(confirm) }
        },
        dismissButton = {
            if (cancel != null) TextButton(onClick = { onClose?.invoke() }, shapes = ButtonDefaults.shapes()) { Text(cancel) }
        },
    )
}
