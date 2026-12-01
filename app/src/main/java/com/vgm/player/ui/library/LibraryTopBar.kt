package com.vgm.player.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.SortOption
import com.vgm.player.ui.components.VgmFilterPill
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmIconSize
import com.vgm.player.ui.theme.VgmMotion
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTheme

enum class LibraryFilterPill(val routeTag: String) {
    ALL("all"),
    SONGS("songs"),
    ALBUMS("albums"),
    ARTISTS("artists"),
    FAVORITES("favorites")
}

@Composable
fun LibraryTopBar(
    selectedPill: LibraryFilterPill,
    onSelectPill: (LibraryFilterPill) -> Unit,
    searchQuery: String,
    isSearchExpanded: Boolean,
    sortOption: SortOption,
    isRefreshing: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOptionChange: (SortOption) -> Unit,
    onOpenDrawer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = VgmTheme.colors
    val reduceMotion = VgmTheme.reduceMotion
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = VgmSpacing.Sm, vertical = VgmSpacing.Xs)
        ) {
            AnimatedContent(
                targetState = isSearchExpanded,
                transitionSpec = {
                    fadeIn(VgmMotion.standardTween(reduceMotion)) togetherWith
                        fadeOut(VgmMotion.fastTween(reduceMotion))
                },
                label = "top_bar_search_transition"
            ) { expanded ->
                if (expanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCloseSearch,
                            modifier = Modifier
                                .size(VgmIconSize.TouchTarget)
                                .testTag("close_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.search_close_desc),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(VgmIconSize.Standard)
                            )
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .testTag("search_songs_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_songs_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(VgmIconSize.Small)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.testTag("clear_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.clear_search_desc),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(VgmIconSize.Small)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = VgmShapes.Pill,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceElevated,
                                unfocusedContainerColor = colors.surfaceElevated,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )

                        Box {
                            IconButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("sort_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.sort_menu_desc),
                                    tint = if (sortMenuExpanded) colors.accent else colors.textPrimary,
                                    modifier = Modifier.size(VgmIconSize.Standard)
                                )
                            }

                            SortDropdownMenu(
                                expanded = sortMenuExpanded,
                                selectedOption = sortOption,
                                onSelectOption = { option ->
                                    sortMenuExpanded = false
                                    onSortOptionChange(option)
                                },
                                onDismiss = { sortMenuExpanded = false }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(VgmIconSize.TouchTarget)
                                .clip(CircleShape)
                                .vgmPressClickable(onClick = onOpenDrawer)
                                .testTag("open_drawer_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "V",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textPrimary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = VgmSpacing.Xs),
                            horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LibraryFilterPill.entries.forEach { pill ->
                                val label = when (pill) {
                                    LibraryFilterPill.ALL -> stringResource(R.string.filter_all)
                                    LibraryFilterPill.SONGS -> stringResource(R.string.tab_songs)
                                    LibraryFilterPill.ALBUMS -> stringResource(R.string.tab_albums)
                                    LibraryFilterPill.ARTISTS -> stringResource(R.string.tab_artists)
                                    LibraryFilterPill.FAVORITES -> stringResource(R.string.filter_favorites_label)
                                }
                                VgmFilterPill(
                                    label = label,
                                    selected = pill == selectedPill,
                                    onClick = { onSelectPill(pill) },
                                    testTag = "filter_pill_${pill.routeTag}"
                                )
                            }
                        }

                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier
                                .size(VgmIconSize.TouchTarget)
                                .testTag("open_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search_open_desc),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(VgmIconSize.Standard)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier
                                    .size(VgmIconSize.TouchTarget)
                                    .testTag("sort_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.sort_menu_desc),
                                    tint = if (sortMenuExpanded) colors.accent else colors.textPrimary,
                                    modifier = Modifier.size(VgmIconSize.Standard)
                                )
                            }

                            SortDropdownMenu(
                                expanded = sortMenuExpanded,
                                selectedOption = sortOption,
                                onSelectOption = { option ->
                                    sortMenuExpanded = false
                                    onSortOptionChange(option)
                                },
                                onDismiss = { sortMenuExpanded = false }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isRefreshing,
            enter = fadeIn(VgmMotion.fastTween(reduceMotion)),
            exit = fadeOut(VgmMotion.fastTween(reduceMotion))
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = colors.accent,
                trackColor = colors.surfaceElevated
            )
        }
    }
}

@Composable
private fun SortDropdownMenu(
    expanded: Boolean,
    selectedOption: SortOption,
    onSelectOption: (SortOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VgmTheme.colors
    val options = listOf(
        SortOption.TITLE_ASC to stringResource(R.string.sort_title_az),
        SortOption.TITLE_DESC to stringResource(R.string.sort_title_za),
        SortOption.ARTIST to stringResource(R.string.sort_by_artist),
        SortOption.ALBUM to stringResource(R.string.sort_by_album),
        SortOption.DATE_ADDED to stringResource(R.string.sort_date_added),
        SortOption.DURATION to stringResource(R.string.sort_by_duration)
    )

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated
    ) {
        options.forEach { (option, label) ->
            val isSelected = option == selectedOption
            DropdownMenuItem(
                text = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) colors.accent else colors.textPrimary
                    )
                },
                trailingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(VgmIconSize.Small)
                        )
                    }
                } else {
                    null
                },
                onClick = { onSelectOption(option) },
                modifier = Modifier.testTag("sort_option_${option.name.lowercase()}")
            )
        }
    }
}
