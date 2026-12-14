package com.pulse.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseTheme

enum class PulseBottomTab(val tag: String) {
    HOME("home"),
    SEARCH("search"),
    LIBRARY("library"),
    VIDEOS("videos")
}

@Composable
fun PulseBottomDock(
    selectedTab: PulseBottomTab,
    onSelectTab: (PulseBottomTab) -> Unit,
    modifier: Modifier = Modifier,
    snackbarContent: @Composable () -> Unit = {},
    miniPlayerContent: @Composable () -> Unit = {}
) {
    val dockColor = PulseTheme.colors.background
    val topGradientFade = remember(dockColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.32f to dockColor.copy(alpha = 0.88f),
                1.0f to dockColor
            )
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        snackbarContent()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(topGradientFade),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            miniPlayerContent()

            PulseBottomNavigationBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab
            )
        }
    }
}

@Composable
fun PulseBottomNavigationBar(
    selectedTab: PulseBottomTab,
    onSelectTab: (PulseBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val activeColor = colors.textPrimary
    val inactiveColor = colors.textSecondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .height(58.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                label = stringResource(R.string.nav_home),
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                selected = selectedTab == PulseBottomTab.HOME,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(PulseBottomTab.HOME) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_home")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_search),
                selectedIcon = Icons.Rounded.Search,
                unselectedIcon = Icons.Outlined.Search,
                selected = selectedTab == PulseBottomTab.SEARCH,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(PulseBottomTab.SEARCH) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_search")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_library),
                selectedIcon = Icons.Rounded.LibraryMusic,
                unselectedIcon = Icons.Outlined.LibraryMusic,
                selected = selectedTab == PulseBottomTab.LIBRARY,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(PulseBottomTab.LIBRARY) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_library")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_videos),
                selectedIcon = Icons.Rounded.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                selected = selectedTab == PulseBottomTab.VIDEOS,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(PulseBottomTab.VIDEOS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_videos")
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) activeColor else inactiveColor
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(PulseIconSize.Standard)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
