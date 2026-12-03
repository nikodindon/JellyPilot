package fr.jellypilot.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.SearchAccount

@Composable
internal fun SearchAccountFilters(
    accounts: List<SearchAccount>,
    all: Boolean,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = all,
                onClick = { onSelect(null) },
                modifier = Modifier.heightIn(min = 48.dp),
                label = { Text(stringResource(R.string.search_all_servers)) },
            )
        }
        items(accounts, key = { it.key }) { account ->
            FilterChip(
                selected = !all && selected == account.key,
                onClick = { onSelect(account.key) },
                modifier = Modifier.heightIn(min = 48.dp),
                label = { Text(account.label) },
            )
        }
    }
}

@Composable
internal fun SearchServerFailure(
    label: String,
    unauthorized: Boolean,
    loading: Boolean,
    onRetry: () -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(if (unauthorized) R.string.search_server_expired else R.string.search_server_unavailable),
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = onRetry, enabled = !loading, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
internal fun SearchAccountDialog(
    label: String,
    opening: Boolean,
    failed: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!opening) onDismiss() },
        title = { Text(stringResource(R.string.search_switch_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.search_switch_body, label))
                if (opening) CircularProgressIndicator()
                if (failed) Text(stringResource(R.string.search_switch_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !opening) {
                Text(stringResource(if (failed) R.string.action_retry else R.string.search_switch_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !opening) { Text(stringResource(R.string.search_switch_cancel)) }
        },
    )
}
