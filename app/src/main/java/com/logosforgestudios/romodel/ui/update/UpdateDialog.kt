package com.logosforgestudios.romodel.ui.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.logosforgestudios.romodel.engine.update.AppUpdater
import com.logosforgestudios.romodel.engine.update.InstallResult
import com.logosforgestudios.romodel.engine.update.ReleaseInfo
import com.logosforgestudios.romodel.engine.update.VerifiedApk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private sealed interface DownloadUiState {
    data object Idle : DownloadUiState
    data class Downloading(val downloaded: Long, val total: Long) : DownloadUiState
    data object Verifying : DownloadUiState
    data class ReadyToInstall(val apk: VerifiedApk) : DownloadUiState
    data class NeedsPermission(val apk: VerifiedApk) : DownloadUiState
    data class Failed(val message: String) : DownloadUiState
}

@Composable
fun UpdateDialog(
    release: ReleaseInfo,
    currentVersion: String,
    isUpdateAvailable: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current

    var dlState by remember(release.tagName) { mutableStateOf<DownloadUiState>(DownloadUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var copiedHash by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            downloadJob?.cancel()
        }
    }

    val startDownloadAndInstall: () -> Unit = {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            dlState = DownloadUiState.Downloading(0L, release.apkAsset?.sizeBytes ?: -1L)
            try {
                val verified = AppUpdater.downloadAndVerifyApk(
                    context = context,
                    release = release,
                    onProgress = { got, total ->
                        dlState = DownloadUiState.Downloading(got, total)
                    },
                    onVerifying = {
                        dlState = DownloadUiState.Verifying
                    }
                )
                when (val installRes = AppUpdater.installApk(context, verified.file)) {
                    InstallResult.Launched -> dlState = DownloadUiState.ReadyToInstall(verified)
                    InstallResult.NeedsUnknownSourcesPermission -> dlState = DownloadUiState.NeedsPermission(verified)
                    is InstallResult.Error -> dlState = DownloadUiState.Failed(installRes.message)
                }
            } catch (_: CancellationException) {
                dlState = DownloadUiState.Idle
            } catch (e: Throwable) {
                dlState = DownloadUiState.Failed(e.message ?: "Download failed.")
            }
        }
    }

    val retryInstall: (VerifiedApk) -> Unit = { apk ->
        when (val res = AppUpdater.installApk(context, apk.file)) {
            InstallResult.Launched -> dlState = DownloadUiState.ReadyToInstall(apk)
            InstallResult.NeedsUnknownSourcesPermission -> {
                runCatching { context.startActivity(AppUpdater.buildUnknownSourcesIntent(context)) }
                dlState = DownloadUiState.NeedsPermission(apk)
            }
            is InstallResult.Error -> dlState = DownloadUiState.Failed(res.message)
        }
    }

    Dialog(
        onDismissRequest = {
            if (dlState !is DownloadUiState.Downloading && dlState !is DownloadUiState.Verifying) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dlState !is DownloadUiState.Verifying,
            dismissOnClickOutside = dlState !is DownloadUiState.Downloading && dlState !is DownloadUiState.Verifying
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 860.dp)
                .fillMaxHeight(0.90f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // FIXED HEADER
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isUpdateAvailable) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isUpdateAvailable) Icons.Rounded.SystemUpdate else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (isUpdateAvailable) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isUpdateAvailable) "Update Available" else "Up to Date",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = release.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (isUpdateAvailable) {
                                        "v$currentVersion -> ${release.tagName}"
                                    } else {
                                        release.tagName
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (release.publishedAt.isNotBlank()) {
                                Text(
                                    text = AppUpdater.formatPublishedDate(release.publishedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            downloadJob?.cancel()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // SCROLLABLE BODY (Metadata + SHA-256 + Progress + Full GitHub Markdown Release Notes)
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Asset & SHA-256 Integrity Bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            dlState is DownloadUiState.ReadyToInstall && (dlState as DownloadUiState.ReadyToInstall).apk.shaVerified ->
                                                Icons.Rounded.VerifiedUser
                                            release.expectedSha256 != null -> Icons.Rounded.Security
                                            else -> Icons.Rounded.Info
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            dlState is DownloadUiState.ReadyToInstall && (dlState as DownloadUiState.ReadyToInstall).apk.shaVerified ->
                                                Color(0xFF34D399)
                                            release.expectedSha256 != null -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = release.apkAsset?.name ?: "No APK attached to this release",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                release.apkAsset?.let { asset ->
                                    Text(
                                        text = AppUpdater.formatBytes(asset.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            val shaText = release.expectedSha256
                            if (shaText != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SHA-256 (${release.shaSource ?: "checksum"}): ${shaText.take(16)}...${shaText.takeLast(12)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(shaText))
                                            copiedHash = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy SHA-256",
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (copiedHash) "Copied" else "Copy",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            } else if (release.apkAsset != null) {
                                Text(
                                    text = "No SHA-256 sidecar published for this release; checksum will still be computed after download.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Download / Verification / Error Status Cards
                    AnimatedVisibility(visible = dlState !is DownloadUiState.Idle) {
                        when (val s = dlState) {
                            is DownloadUiState.Downloading -> {
                                val fraction = if (s.total > 0L) (s.downloaded.toFloat() / s.total.toFloat()).coerceIn(0f, 1f) else -1f
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Downloading update...",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = if (fraction >= 0f) {
                                                    "${(fraction * 100).toInt()}% (${AppUpdater.formatBytes(s.downloaded)} / ${AppUpdater.formatBytes(s.total)})"
                                                } else {
                                                    AppUpdater.formatBytes(s.downloaded)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        if (fraction >= 0f) {
                                            LinearProgressIndicator(
                                                progress = { fraction },
                                                strokeCap = StrokeCap.Round,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(7.dp)
                                                    .clip(CircleShape)
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                strokeCap = StrokeCap.Round,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(7.dp)
                                                    .clip(CircleShape)
                                            )
                                        }
                                    }
                                }
                            }

                            DownloadUiState.Verifying -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Verifying SHA-256 checksum before installing...",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }

                            is DownloadUiState.ReadyToInstall -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = Color(0xFF34D399),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (s.apk.shaVerified) {
                                                    "SHA-256 verified! Installer launched."
                                                } else {
                                                    "Download complete. Installer launched."
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "SHA-256: ${s.apk.computedSha256}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            is DownloadUiState.NeedsPermission -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Allow \"Install unknown apps\" for RoModel, then tap Install Update.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            is DownloadUiState.Failed -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = s.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            DownloadUiState.Idle -> Unit
                        }
                    }

                    // Full GitHub Flavored Markdown Release Notes
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Release Notes",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            GitHubMarkdownView(
                                markdown = release.bodyMarkdown.ifBlank { "_No release notes provided._" },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // FIXED FOOTER
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(release.htmlUrl) } },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub", style = MaterialTheme.typography.labelLarge)
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    when (val s = dlState) {
                        is DownloadUiState.Downloading -> {
                            TextButton(
                                onClick = {
                                    downloadJob?.cancel()
                                    dlState = DownloadUiState.Idle
                                }
                            ) {
                                Text("Cancel")
                            }
                        }

                        DownloadUiState.Verifying -> {
                            TextButton(enabled = false, onClick = {}) {
                                Text("Verifying...")
                            }
                        }

                        is DownloadUiState.NeedsPermission -> {
                            TextButton(onClick = onDismiss) { Text("Later") }
                            Button(
                                onClick = { retryInstall(s.apk) },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.InstallMobile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Install Update", fontWeight = FontWeight.Bold)
                            }
                        }

                        is DownloadUiState.ReadyToInstall -> {
                            TextButton(onClick = onDismiss) { Text("Close") }
                            FilledTonalButton(
                                onClick = { retryInstall(s.apk) },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.InstallMobile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Install Again", fontWeight = FontWeight.Bold)
                            }
                        }

                        else -> {
                            TextButton(onClick = onDismiss) {
                                Text(if (isUpdateAvailable) "Later" else "Close")
                            }
                            if (release.apkAsset != null) {
                                Button(
                                    onClick = startDownloadAndInstall,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            dlState is DownloadUiState.Failed -> "Retry Download"
                                            isUpdateAvailable -> "Download & Install"
                                            else -> "Reinstall APK"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// GITHUB-FLAVORED MARKDOWN PARSER & COMPOSE RENDERER
// ============================================================================

internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletItem(val indent: Int, val text: String, val checked: Boolean? = null) : MdBlock
    data class OrderedItem(val indent: Int, val number: String, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class BlockQuote(val alertType: String?, val lines: List<String>) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
private val RULE_REGEX = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val TASK_ITEM_REGEX = Regex("^(\\s*)[-*+]\\s+\\[([ xX])]\\s+(.*)$")
private val BULLET_REGEX = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val ORDERED_REGEX = Regex("^(\\s*)(\\d+\\.)\\s+(.*)$")
private val ALERT_REGEX = Regex("^\\[!([A-Z]+)]\\s*(.*)$")
private val TABLE_SEP_REGEX = Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)*\\|?\\s*$")
private val HTML_COMMENT_REGEX = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)

internal fun parseGitHubMarkdown(raw: String): List<MdBlock> {
    val cleaned = raw
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace(HTML_COMMENT_REGEX, "")
    val lines = cleaned.split('\n')
    val blocks = ArrayList<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code block
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val fence = trimmed.take(3)
            val lang = trimmed.substring(3).trim()
            val codeLines = ArrayList<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            continue
        }

        // Horizontal rule
        if (RULE_REGEX.matches(line)) {
            blocks.add(MdBlock.Rule)
            i++
            continue
        }

        // Heading
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            blocks.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Blockquote / GitHub Alert
        if (trimmed.startsWith(">")) {
            val qLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                qLines.add(lines[i].trim().removePrefix(">").removePrefix(" "))
                i++
            }
            var alertType: String? = null
            if (qLines.isNotEmpty()) {
                val am = ALERT_REGEX.matchEntire(qLines[0].trim())
                if (am != null) {
                    alertType = am.groupValues[1]
                    val rest = am.groupValues[2].trim()
                    qLines.removeAt(0)
                    if (rest.isNotEmpty()) qLines.add(0, rest)
                }
            }
            blocks.add(MdBlock.BlockQuote(alertType, qLines))
            continue
        }

        // GFM Table
        if (trimmed.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1])) {
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].trim().contains('|') && lines[i].isNotBlank()) {
                rows.add(splitTableRow(lines[i].trim()))
                i++
            }
            blocks.add(MdBlock.Table(headers, rows))
            continue
        }

        // Task list item
        val taskMatch = TASK_ITEM_REGEX.matchEntire(line)
        if (taskMatch != null) {
            val indent = taskMatch.groupValues[1].length / 2
            val checked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
            blocks.add(MdBlock.BulletItem(indent, taskMatch.groupValues[3].trim(), checked))
            i++
            continue
        }

        // Bullet list item
        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            val indent = bulletMatch.groupValues[1].length / 2
            blocks.add(MdBlock.BulletItem(indent, bulletMatch.groupValues[2].trim(), null))
            i++
            continue
        }

        // Ordered list item
        val orderedMatch = ORDERED_REGEX.matchEntire(line)
        if (orderedMatch != null) {
            val indent = orderedMatch.groupValues[1].length / 2
            blocks.add(MdBlock.OrderedItem(indent, orderedMatch.groupValues[2], orderedMatch.groupValues[3].trim()))
            i++
            continue
        }

        // Paragraph (merge contiguous plain lines)
        val para = StringBuilder(trimmed)
        i++
        while (i < lines.size) {
            val next = lines[i]
            val nt = next.trim()
            if (nt.isEmpty() ||
                nt.startsWith("```") ||
                nt.startsWith("~~~") ||
                nt.startsWith(">") ||
                HEADING_REGEX.matches(nt) ||
                RULE_REGEX.matches(next) ||
                TASK_ITEM_REGEX.matches(next) ||
                BULLET_REGEX.matches(next) ||
                ORDERED_REGEX.matches(next) ||
                (nt.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1]))
            ) {
                break
            }
            para.append(' ').append(nt)
            i++
        }
        blocks.add(MdBlock.Paragraph(para.toString()))
    }

    return blocks
}

private fun splitTableRow(row: String): List<String> =
    row.removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

@Composable
fun GitHubMarkdownView(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseGitHubMarkdown(markdown) }
    val clipboard = LocalClipboardManager.current

    val primary = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.onSurface
    val linkStyles = remember(primary) {
        TextLinkStyles(
            style = SpanStyle(
                color = primary,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium
            )
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        3 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }
                    val topPad = if (block.level <= 2) 6.dp else 3.dp
                    Column(modifier = Modifier.padding(top = topPad)) {
                        Text(
                            text = buildInlineMarkdown(block.text, codeBg, codeFg, linkStyles),
                            style = style,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (block.level <= 2) {
                            Spacer(Modifier.height(3.dp))
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                        }
                    }
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, codeBg, codeFg, linkStyles),
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                    )
                }

                is MdBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (block.checked != null) {
                            Icon(
                                imageVector = if (block.checked) {
                                    Icons.Rounded.CheckBox
                                } else {
                                    Icons.Rounded.CheckBoxOutlineBlank
                                },
                                contentDescription = null,
                                tint = if (block.checked) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(14.dp)
                            )
                        } else {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = primary,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                        }
                        Text(
                            text = buildInlineMarkdown(block.text, codeBg, codeFg, linkStyles),
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.OrderedItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = block.number,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = primary
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, codeBg, codeFg, linkStyles),
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = block.language.ifBlank { "text" },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(block.code)) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy code",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp)
                            )
                        }
                    }
                }

                is MdBlock.BlockQuote -> {
                    val accent = when (block.alertType) {
                        "WARNING", "CAUTION" -> Color(0xFFF59E0B)
                        "IMPORTANT" -> Color(0xFFA78BFA)
                        "TIP" -> Color(0xFF34D399)
                        "NOTE" -> primary
                        else -> MaterialTheme.colorScheme.outline
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(accent)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (block.alertType != null) {
                                    Text(
                                        text = block.alertType,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                                Text(
                                    text = buildInlineMarkdown(
                                        block.lines.joinToString(" "),
                                        codeBg,
                                        codeFg,
                                        linkStyles
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }

                is MdBlock.Table -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                block.headers.forEach { cell ->
                                    Text(
                                        text = buildInlineMarkdown(cell, codeBg, codeFg, linkStyles),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.widthIn(min = 90.dp, max = 260.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            block.rows.forEachIndexed { idx, row ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                }
                                Row(
                                    modifier = Modifier.padding(vertical = 5.dp, horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    block.headers.indices.forEach { colIdx ->
                                        val cell = row.getOrElse(colIdx) { "" }
                                        Text(
                                            text = buildInlineMarkdown(cell, codeBg, codeFg, linkStyles),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                            modifier = Modifier.widthIn(min = 90.dp, max = 260.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                MdBlock.Rule -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`]+`)|(\[([^\]]+)]\((https?://[^)\s]+)\))|(\*\*\*([^*]+)\*\*\*)|(\*\*([^*]+)\*\*)|(__([^_]+)__)|(~~([^~]+)~~)|(\*([^*]+)\*)|(_([^_\s][^_]*)_)|(https?://[^\s)<>]+)"""
)

private fun buildInlineMarkdown(
    text: String,
    codeBg: Color,
    codeFg: Color,
    linkStyles: TextLinkStyles
): AnnotatedString = buildAnnotatedString {
    val sanitized = text.replace("<br>", "\n").replace("<br/>", "\n").replace("<br />", "\n")
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(sanitized)) {
        if (match.range.first > cursor) {
            append(sanitized.substring(cursor, match.range.first))
        }
        val g = match.groupValues
        when {
            g[1].isNotEmpty() -> { // `code`
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        background = codeBg,
                        color = codeFg
                    )
                ) {
                    append(" ${g[1].substring(1, g[1].length - 1)} ")
                }
            }
            g[2].isNotEmpty() -> { // [label](url)
                withLink(LinkAnnotation.Url(g[4], linkStyles)) {
                    append(g[3])
                }
            }
            g[5].isNotEmpty() -> { // ***bold italic***
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    append(g[6])
                }
            }
            g[7].isNotEmpty() -> { // **bold**
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(g[8])
                }
            }
            g[9].isNotEmpty() -> { // __bold__
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(g[10])
                }
            }
            g[11].isNotEmpty() -> { // ~~strike~~
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(g[12])
                }
            }
            g[13].isNotEmpty() -> { // *italic*
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(g[14])
                }
            }
            g[15].isNotEmpty() -> { // _italic_
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(g[16])
                }
            }
            g[17].isNotEmpty() -> { // bare https:// URL
                val url = g[17].trimEnd('.', ',', ';', ':')
                val trailing = g[17].substring(url.length)
                withLink(LinkAnnotation.Url(url, linkStyles)) {
                    append(url)
                }
                if (trailing.isNotEmpty()) append(trailing)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < sanitized.length) {
        append(sanitized.substring(cursor))
    }
}
