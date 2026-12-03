package fr.jellypilot.app.feature.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.BuildConfig
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.theme.ThemeMode

@Composable
@Suppress("LongMethod")
fun ProfileScreen(
    onSignedOut: () -> Unit,
    onConnectionChanged: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val signedOut by viewModel.signedOut.collectAsStateWithLifecycle()
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
    var editConnection by rememberSaveable { mutableStateOf(false) }
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val savedServers by viewModel.savedServers.collectAsStateWithLifecycle()
    var selectedServer by remember { mutableStateOf<fr.jellypilot.app.core.datastore.SavedServer?>(null) }
    if (connection == "error" && !editConnection) {
        AlertDialog(
            onDismissRequest = viewModel::resetConnection,
            title = { Text(stringResource(R.string.saved_server_switch_failed)) },
            text = { Text(stringResource(R.string.saved_server_switch_failed_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetConnection()
                    editConnection = true
                }) {
                    Text(stringResource(R.string.connection_edit))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::resetConnection) { Text(stringResource(R.string.action_close_quality)) }
            },
        )
    }
    LaunchedEffect(connection) {
        if (connection == "success") onConnectionChanged()
    }

    LaunchedEffect(signedOut) {
        if (signedOut) onSignedOut()
    }

    LazyColumn(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.profile_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        item(key = "downloads") {
            OutlinedButton(onClick = onOpenDownloads) { Text(stringResource(R.string.downloads_title)) }
        }

        item(key = "account") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text =
                                settings.userName
                                    .orEmpty()
                                    .take(1)
                                    .uppercase()
                                    .ifBlank { "?" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Column {
                        Text(
                            text = settings.userName ?: stringResource(R.string.profile_no_session),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text =
                                stringResource(
                                    R.string.profile_account_server,
                                    settings.serverName ?: settings.serverUrl.orEmpty(),
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item(key = "server") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.profile_server),
                    style = MaterialTheme.typography.titleMedium,
                )
                SettingCard(
                    icon = Icons.Rounded.Dns,
                    title = settings.serverName ?: stringResource(R.string.profile_no_session),
                    subtitle =
                        settings.serverVersion?.let {
                            stringResource(R.string.profile_server_value, settings.serverUrl.orEmpty(), it)
                        },
                )
                OutlinedButton(onClick = {
                    viewModel.resetConnection()
                    selectedServer = null
                    editConnection = true
                }) {
                    Text(stringResource(R.string.connection_edit))
                }
            }
        }

        item(key = "saved-servers") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.saved_servers), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.saved_servers_note), style = MaterialTheme.typography.bodySmall)
                if (connection == "loading") {
                    Text(stringResource(R.string.saved_server_switching), style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = {
                    viewModel.resetConnection()
                    selectedServer = null
                    editConnection = true
                }) { Text(stringResource(R.string.saved_server_add)) }
                savedServers.forEach { server ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            selectedServer = server
                            viewModel.resetConnection()
                            if (viewModel.hasSavedSession(server)) {
                                viewModel.switchServer(server)
                            } else {
                                editConnection = true
                            }
                        }, enabled = connection != "loading", modifier = Modifier.weight(1f)) {
                            Column {
                                Text(server.name)
                                Text("${server.username} · ${server.url}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        TextButton(
                            enabled = connection != "loading",
                            onClick = { viewModel.forgetServer(server) },
                        ) { Text(stringResource(R.string.saved_server_forget)) }
                    }
                }
            }
        }

        item(key = "appearance") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.profile_appearance),
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.profile_theme),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeOption(
                                ThemeMode.System,
                                R.string.theme_system,
                                settings.themeMode,
                                viewModel::setThemeMode,
                            )
                            ThemeOption(
                                ThemeMode.Light,
                                R.string.theme_light,
                                settings.themeMode,
                                viewModel::setThemeMode,
                            )
                            ThemeOption(
                                ThemeMode.Dark,
                                R.string.theme_dark,
                                settings.themeMode,
                                viewModel::setThemeMode,
                            )
                        }
                        Text(
                            text = stringResource(R.string.profile_theme_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.profile_dynamic_color),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = stringResource(R.string.profile_dynamic_color_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            )
                        }
                    }
                }
            }
        }

        item(key = "about") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.profile_about),
                    style = MaterialTheme.typography.titleMedium,
                )
                SettingCard(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.app_name),
                    subtitle = stringResource(R.string.profile_version, BuildConfig.VERSION_NAME),
                )
            }
        }

        item(key = "logout") {
            OutlinedButton(
                onClick = { showLogoutDialog = true },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.action_logout))
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (editConnection) {
        ConnectionDialog(
            initialUrl = selectedServer?.url ?: settings.serverUrl.orEmpty(),
            initialUsername = selectedServer?.username ?: settings.userName.orEmpty(),
            status = connection,
            onDismiss = { editConnection = false },
            onSave = viewModel::updateConnection,
        )
    }
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.profile_logout_confirm_title)) },
            text = { Text(stringResource(R.string.profile_logout_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.signOut()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_logout),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ThemeOption(
    mode: ThemeMode,
    labelRes: Int,
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    FilterChip(
        selected = current == mode,
        onClick = { onSelect(mode) },
        label = {
            Text(
                text = stringResource(labelRes),
                maxLines = 1,
                softWrap = false,
            )
        },
        colors =
            androidx.compose.material3.FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
    )
}

@Composable
private fun SettingCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
