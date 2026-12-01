package fr.jellypilot.app.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.PlaybackQuality

internal fun qualityLabel(quality: PlaybackQuality): Int =
    when (quality) {
        PlaybackQuality.Original -> R.string.quality_original
        PlaybackQuality.FullHd -> R.string.quality_full_hd
        PlaybackQuality.Hd -> R.string.quality_hd
        PlaybackQuality.Standard -> R.string.quality_standard
        PlaybackQuality.Low -> R.string.quality_low
        PlaybackQuality.VeryLow -> R.string.quality_very_low
    }

internal fun qualityShortLabel(quality: PlaybackQuality): Int =
    when (quality) {
        PlaybackQuality.Original -> R.string.quality_auto_short
        PlaybackQuality.FullHd -> R.string.quality_1080_short
        PlaybackQuality.Hd -> R.string.quality_720_short
        PlaybackQuality.Standard -> R.string.quality_480_short
        PlaybackQuality.Low -> R.string.quality_360_short
        PlaybackQuality.VeryLow -> R.string.quality_240_short
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoQualitySheet(
    selected: PlaybackQuality,
    changing: Boolean,
    onDismiss: () -> Unit,
    onSelect: (PlaybackQuality) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(
                    rememberScrollState(),
                ).navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.player_quality),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                stringResource(R.string.player_quality_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            if (changing) {
                Row(
                    Modifier.padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(stringResource(R.string.player_quality_changing))
                }
            }
            PlaybackQuality.entries.forEach { quality ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = 56.dp,
                        ).selectable(
                            selected = selected == quality,
                            enabled = !changing,
                            role = Role.RadioButton,
                            onClick = { onSelect(quality) },
                        ).padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    RadioButton(selected = selected == quality, onClick = null, enabled = !changing)
                    Text(stringResource(qualityLabel(quality)), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
internal fun QualityErrorDialog(
    show: Boolean,
    onDismiss: () -> Unit,
) {
    if (show) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.player_quality_failed_title)) },
            text = { Text(stringResource(R.string.player_quality_failed_body)) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close_quality)) } },
        )
    }
}
