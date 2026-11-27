package com.vgm.player.ui.components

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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R

enum class VgmBottomTab(val tag: String) {
    HOME("home"),
    SEARCH("search"),
    LIBRARY("library"),
    VIDEOS("videos")
}

@Composable
fun VgmBottomDock(
    selectedTab: VgmBottomTab,
    onSelectTab: (VgmBottomTab) -> Unit,
    modifier: Modifier = Modifier,
    snackbarContent: @Composable () -> Unit = {},
    miniPlayerContent: @Composable () -> Unit = {}
) {
    val dockColor = MaterialTheme.colorScheme.background
    val topGradientFade = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color.Transparent,
            0.35f to dockColor.copy(alpha = 0.86f),
            1.0f to dockColor
        )
    )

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

            VgmBottomNavigationBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab
            )
        }
    }
}

@Composable
fun VgmBottomNavigationBar(
    selectedTab: VgmBottomTab,
    onSelectTab: (VgmBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.onBackground
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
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
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                selected = selectedTab == VgmBottomTab.HOME,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(VgmBottomTab.HOME) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_home")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_search),
                selectedIcon = Icons.Filled.Search,
                unselectedIcon = Icons.Outlined.Search,
                selected = selectedTab == VgmBottomTab.SEARCH,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(VgmBottomTab.SEARCH) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_search")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_library),
                selectedIcon = Icons.Filled.LibraryMusic,
                unselectedIcon = Icons.Outlined.LibraryMusic,
                selected = selectedTab == VgmBottomTab.LIBRARY,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(VgmBottomTab.LIBRARY) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_nav_library")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_videos),
                selectedIcon = Icons.Filled.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                selected = selectedTab == VgmBottomTab.VIDEOS,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                onClick = { onSelectTab(VgmBottomTab.VIDEOS) },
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
            .defaultMinSize(minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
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
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 11.sp
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
