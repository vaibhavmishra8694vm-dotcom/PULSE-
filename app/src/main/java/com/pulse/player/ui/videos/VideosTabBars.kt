package com.pulse.player.ui.videos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.Video
import com.pulse.player.ui.components.PulseFilterPill
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
internal fun VideosTopArea(
    uiState: VideosUiState,
    activeVideoScope: List<Video>,
    useTrashDeleteLabel: Boolean,
    onSelectPill: (VideoFilterPill) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenSortDialog: () -> Unit,
    onStartSelectFromMenu: () -> Unit,
    onRequestClearHistory: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitSelectionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onAddSelectedToFavorites: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onExitTrashSelectionMode: () -> Unit,
    onSelectAllTrashed: () -> Unit,
    onRestoreSelectedTrashed: () -> Unit,
    onDeleteSelectedTrashedForever: () -> Unit
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion
    var overflowExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isPermissionGranted = uiState.permissionState == VideoPermissionState.GRANTED

    LaunchedEffect(uiState.isSearchActive) {
        if (uiState.isSearchActive) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs)
        ) {
            when {
                uiState.isTrashSelectionMode -> {
                    val selectedCount = uiState.trashedVideos.count { it.id in uiState.selectedTrashedVideoIds }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onExitTrashSelectionMode,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("trash_exit_selection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.videos_clear_selection_desc),
                                tint = colors.textPrimary
                            )
                        }
                        Text(
                            text = pluralStringResource(
                                R.plurals.videos_selected_count,
                                selectedCount,
                                selectedCount
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f).padding(horizontal = PulseSpacing.Xs),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = onSelectAllTrashed,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("trash_select_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(R.string.videos_select_all_desc),
                                tint = colors.textPrimary
                            )
                        }
                        IconButton(
                            onClick = onRestoreSelectedTrashed,
                            enabled = selectedCount > 0,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("trash_restore_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestoreFromTrash,
                                contentDescription = stringResource(R.string.videos_trash_restore),
                                tint = if (selectedCount > 0) colors.accent else colors.textTertiary
                            )
                        }
                        IconButton(
                            onClick = onDeleteSelectedTrashedForever,
                            enabled = selectedCount > 0,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("trash_delete_forever_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = stringResource(R.string.videos_trash_delete_forever),
                                tint = if (selectedCount > 0) colors.destructive else colors.textTertiary
                            )
                        }
                    }
                }

                uiState.isSelectionMode -> {
                    val selectedCount = activeVideoScope.count { it.id in uiState.selectedVideoIds }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onExitSelectionMode,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_exit_selection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.videos_clear_selection_desc),
                                tint = colors.textPrimary
                            )
                        }
                        Text(
                            text = pluralStringResource(
                                R.plurals.videos_selected_count,
                                selectedCount,
                                selectedCount
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f).padding(horizontal = PulseSpacing.Xs),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = onSelectAll,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_select_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(R.string.videos_select_all_desc),
                                tint = colors.textPrimary
                            )
                        }
                        IconButton(
                            onClick = onAddSelectedToFavorites,
                            enabled = selectedCount > 0,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_favorite_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(R.string.videos_add_favorites_selected_desc),
                                tint = if (selectedCount > 0) colors.accent else colors.textTertiary
                            )
                        }
                        IconButton(
                            onClick = onShareSelected,
                            enabled = selectedCount > 0,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_share_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.videos_share_selected_desc),
                                tint = if (selectedCount > 0) colors.textPrimary else colors.textTertiary
                            )
                        }
                        IconButton(
                            onClick = onDeleteSelected,
                            enabled = selectedCount > 0,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_delete_selected_button")
                        ) {
                            Icon(
                                imageVector = if (useTrashDeleteLabel) Icons.Rounded.DeleteOutline else Icons.Rounded.Delete,
                                contentDescription = stringResource(
                                    if (useTrashDeleteLabel) R.string.videos_menu_move_to_trash
                                    else R.string.videos_delete_selected_desc
                                ),
                                tint = if (selectedCount > 0) colors.destructive else colors.textTertiary
                            )
                        }
                    }
                }

                uiState.isSearchActive -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCloseSearch,
                            modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_close_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.search_close_desc),
                                tint = colors.textPrimary
                            )
                        }
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .testTag("videos_search_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.videos_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(PulseIconSize.Small)
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.testTag("videos_clear_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = stringResource(R.string.clear_search_desc),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(PulseIconSize.Compact)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceElevated,
                                unfocusedContainerColor = colors.surfaceElevated,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                cursorColor = colors.accent
                            ),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.videos_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f).padding(start = PulseSpacing.Sm)
                        )

                        if (isPermissionGranted) {
                            if (uiState.selectedPill == VideoFilterPill.RECENT && uiState.recentPlayedVideos.isNotEmpty()) {
                                IconButton(
                                    onClick = onRequestClearHistory,
                                    modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_clear_history_top_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = stringResource(R.string.videos_recent_clear_history),
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenSearch,
                                modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.search_open_desc),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenSortDialog,
                                modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.videos_sort_desc),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.size(PulseIconSize.TouchTarget).testTag("videos_overflow_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.videos_menu_desc),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                shape = PulseShapes.Medium,
                                containerColor = colors.surfaceElevated
                            ) {
                                if (isPermissionGranted) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.videos_menu_select), color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.CheckBox,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(PulseIconSize.Small)
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onStartSelectFromMenu()
                                        },
                                        modifier = Modifier.testTag("videos_menu_select")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.videos_menu_refresh), color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(PulseIconSize.Small)
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onRefresh()
                                        },
                                        modifier = Modifier.testTag("videos_menu_refresh")
                                    )
                                    if (uiState.selectedPill == VideoFilterPill.RECENT && uiState.recentPlayedVideos.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.videos_recent_clear_history), color = colors.textPrimary) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.DeleteSweep,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(PulseIconSize.Small)
                                                )
                                            },
                                            onClick = {
                                                overflowExpanded = false
                                                onRequestClearHistory()
                                            },
                                            modifier = Modifier.testTag("videos_menu_clear_history")
                                        )
                                    }
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.videos_menu_settings), color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Settings,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(PulseIconSize.Small)
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("videos_menu_settings")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isPermissionGranted && !uiState.isSearchActive && !uiState.isSelectionMode && !uiState.isTrashSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VideoFilterPill.entries.forEach { pill ->
                    val label = when (pill) {
                        VideoFilterPill.FOLDERS -> stringResource(R.string.videos_pill_folders)
                        VideoFilterPill.RECENT -> stringResource(R.string.videos_pill_recent)
                        VideoFilterPill.ALL_VIDEOS -> stringResource(R.string.videos_pill_all)
                        VideoFilterPill.FAVORITES -> stringResource(R.string.videos_pill_favorites)
                        VideoFilterPill.TRASH -> stringResource(R.string.videos_pill_trash)
                        VideoFilterPill.NETWORK -> stringResource(R.string.videos_pill_network)
                    }
                    PulseFilterPill(
                        label = label,
                        selected = uiState.selectedPill == pill,
                        onClick = { onSelectPill(pill) },
                        testTag = "videos_pill_${pill.tag}"
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.isRefreshing && isPermissionGranted,
            enter = fadeIn(PulseMotion.fastTween(reduceMotion)),
            exit = fadeOut(PulseMotion.fastTween(reduceMotion))
        ) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = colors.accent,
                trackColor = colors.surfaceElevated
            )
        }
    }
}
