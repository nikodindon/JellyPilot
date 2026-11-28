package fr.jellypilot.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R

@Composable
fun ConnectionDialog(
    initialUrl: String,
    initialUsername: String,
    status: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    val loading = status == "loading"
    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text(stringResource(R.string.connection_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    url,
                    { url = it },
                    enabled = !loading,
                    singleLine = true,
                    label = { Text(stringResource(R.string.connection_url)) },
                )
                OutlinedTextField(
                    username,
                    { username = it },
                    enabled = !loading,
                    singleLine = true,
                    label = { Text(stringResource(R.string.connection_username)) },
                )
                OutlinedTextField(
                    password,
                    { password = it },
                    enabled = !loading,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.connection_password)) },
                )
                Text(stringResource(R.string.connection_note))
                if (url.trim().startsWith("http://")) Text(stringResource(R.string.connection_http))
                if (status ==
                    "error"
                ) {
                    Text(stringResource(R.string.connection_error), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(url, username, password) },
                enabled =
                    !loading && url.isNotBlank() && username.isNotBlank(),
            ) {
                Text(stringResource(if (loading) R.string.connection_loading else R.string.connection_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
