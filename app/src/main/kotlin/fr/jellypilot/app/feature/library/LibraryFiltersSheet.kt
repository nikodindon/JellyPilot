package fr.jellypilot.app.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.LibraryOptions
import fr.jellypilot.app.domain.model.LibrarySort

internal fun librarySortLabel(sort: LibrarySort): Int =
    when (sort) {
        LibrarySort.Recent -> R.string.library_sort_recent
        LibrarySort.Name -> R.string.library_sort_name
        LibrarySort.Year -> R.string.library_sort_year
        LibrarySort.Rating -> R.string.library_sort_rating
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryFiltersSheet(
    initial: LibraryOptions,
    onDismiss: () -> Unit,
    onApply: (LibraryOptions) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.library_filters), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.library_sort_heading), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LibrarySort.entries.forEach { sort ->
                    FilterChip(
                        selected = draft.sort == sort,
                        onClick = { draft = draft.copy(sort = sort) },
                        label = { Text(stringResource(librarySortLabel(sort))) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text(stringResource(R.string.library_filter_heading), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = draft.favoritesOnly,
                    onClick = {
                        draft =
                            draft.copy(favoritesOnly = !draft.favoritesOnly)
                    },
                    label = { Text(stringResource(R.string.library_favorites)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = draft.unplayedOnly,
                    onClick = {
                        draft =
                            draft.copy(unplayedOnly = !draft.unplayedOnly)
                    },
                    label = { Text(stringResource(R.string.library_unplayed)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    draft = LibraryOptions()
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.filters_reset)) }
                Button(onClick = {
                    onApply(draft)
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.filters_apply)) }
            }
        }
    }
}
