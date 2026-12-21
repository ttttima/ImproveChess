package com.improvechess.ui.screens

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.improvechess.appContainer
import com.improvechess.update.ReleaseInfo
import com.improvechess.update.UpdateState
import java.util.Locale

/**
 * Shows the updater's state. With [showIdle] false (Home screen) nothing is drawn unless
 * there is something to act on: a new version, a download in progress or a failed update.
 */
@Composable
fun UpdateCard(state: UpdateState, showIdle: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val updater = context.appContainer.updater
    // Back from the "allow installs" screen: carry on if the permission was granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val s = updater.state.value
        if (s is UpdateState.NeedsInstallPermission && updater.canInstall()) updater.downloadAndInstall(s.release)
    }
    val actionable = state is UpdateState.Available || state is UpdateState.Downloading ||
        state is UpdateState.Installing || state is UpdateState.NeedsInstallPermission ||
        (state is UpdateState.Failed && state.release != null)
    val visible = state !is UpdateState.Idle && (showIdle || actionable)
    // Keep drawing the last state while the card fades out.
    var shown by remember { mutableStateOf(state) }
    if (visible) shown = state
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) { UpdateCardContent(shown, updater, context) }
}

@Composable
private fun UpdateCardContent(state: UpdateState, updater: com.improvechess.update.Updater, context: android.content.Context) {
    val actionable = state is UpdateState.Available || state is UpdateState.Downloading ||
        state is UpdateState.Installing || state is UpdateState.NeedsInstallPermission ||
        (state is UpdateState.Failed && state.release != null)
    Card(
        Modifier.fillMaxWidth().animateContentSize(),
        colors = if (actionable) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(16.dp)) {
            when (state) {
                UpdateState.Idle -> Unit
                UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp).width(20.dp).height(20.dp), strokeWidth = 2.dp)
                    Text("Checking GitHub…")
                }
                is UpdateState.UpToDate -> Text(
                    if (state.latestTag == null) "No release with an APK found yet."
                    else "You have the latest version (${state.latestTag.removePrefix("v")}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                is UpdateState.Available -> {
                    Header(state.release, "New version ${state.release.versionName}")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { updater.downloadAndInstall(state.release) }) { Text("Update now") }
                }
                is UpdateState.Downloading -> {
                    Text("Downloading ${state.release.versionName}…", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val p = state.progress
                    if (p == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text(
                        listOfNotNull(p?.let { "${(it * 100).toInt()}%" }, sizeText(state.release.apkSize)).joinToString(" of "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                is UpdateState.Installing -> Text(
                    "Installing ${state.release.versionName}. Confirm on Android's screen; the app restarts on the new version.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                is UpdateState.NeedsInstallPermission -> {
                    Header(state.release, "New version ${state.release.versionName}")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Android needs your permission for ImproveChess to install its own updates. " +
                            "Turn on \"Allow from this source\", then come back.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { context.startActivity(updater.installPermissionIntent()) }) { Text("Allow installs") }
                }
                is UpdateState.Failed -> {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        state.release?.let { updater.downloadAndInstall(it) } ?: updater.check()
                    }) { Text("Try again") }
                }
            }
        }
    }
}

@Composable
private fun Header(release: ReleaseInfo, title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    sizeText(release.apkSize)?.let { Text("Download $it", style = MaterialTheme.typography.bodySmall) }
    if (release.notes.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        Text(release.notes, style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis)
    }
}

private fun sizeText(bytes: Long): String? =
    if (bytes <= 0) null else String.format(Locale.ROOT, "%.0f MB", bytes / 1_000_000.0)
