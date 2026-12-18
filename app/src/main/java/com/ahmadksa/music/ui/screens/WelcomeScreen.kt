package com.ahmadksa.music.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ahmadksa.music.R
import com.ahmadksa.music.container
import com.ahmadksa.music.ui.components.BreathingShape
import com.ahmadksa.music.ui.mediaPermissions
import com.ahmadksa.music.ui.openAppSettings

/** First launch: one idea, one button. */
@Composable
fun WelcomeScreen(onResult: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Android stops showing the dialog after two refusals; only the system settings can help then.
        blocked = !context.container.media.canReadAudio() &&
            activity?.shouldShowRequestPermissionRationale(mediaPermissions.first()) == false
        onResult()
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BreathingShape(
                Icons.Rounded.MusicNote,
                240.dp,
                container = MaterialTheme.colorScheme.primary,
                tint = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.height(48.dp))
            Text(
                stringResource(R.string.permission_title),
                style = MaterialTheme.typography.displaySmallEmphasized,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(if (blocked) R.string.permission_denied_body else R.string.permission_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 460.dp),
            )
            Spacer(Modifier.height(40.dp))
            Button(
                onClick = { if (blocked) context.openAppSettings() else launcher.launch(mediaPermissions) },
                shapes = ButtonDefaults.shapesFor(72.dp),
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().heightIn(min = 72.dp),
            ) {
                Text(
                    stringResource(if (blocked) R.string.permission_settings else R.string.permission_allow),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
            }
        }
    }
}
