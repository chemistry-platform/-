package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Enter-always collapsing header state:
 * - Scrolling down collapses the header completely so lists reclaim the whole viewport.
 * - Even a slight scroll up reveals the header immediately.
 */
@Stable
class EnterAlwaysHeaderState {
    var headerHeightPx by mutableIntStateOf(0)
    var offsetPx by mutableFloatStateOf(0f)

    val isCollapsed: Boolean
        get() = headerHeightPx > 0 && offsetPx <= -headerHeightPx * 0.6f

    val visibleHeightPx: Int
        get() = (headerHeightPx + offsetPx).roundToInt().coerceIn(0, headerHeightPx.coerceAtLeast(0))

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val delta = available.y
            val maxH = headerHeightPx.toFloat()
            if (maxH <= 0f) return Offset.Zero
            val oldOffset = offsetPx
            val newOffset = (oldOffset + delta).coerceIn(-maxH, 0f)
            offsetPx = newOffset
            return Offset.Zero
        }
    }

    fun expand() {
        offsetPx = 0f
    }
}

@Composable
fun rememberEnterAlwaysHeaderState(): EnterAlwaysHeaderState =
    remember { EnterAlwaysHeaderState() }

/**
 * Reusable container giving screens a smooth enter-always collapsing header and compact floating
 * Search + Back-to-top quick buttons whenever the header has scrolled out of view.
 */
@Composable
fun CollapsingHeaderContainer(
    modifier: Modifier = Modifier,
    headerState: EnterAlwaysHeaderState = rememberEnterAlwaysHeaderState(),
    listState: LazyListState? = null,
    onSearchAction: (() -> Unit)? = null,
    searchTag: String = "floating_search_button",
    topTag: String = "floating_back_to_top_button",
    header: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val coroutineScope = rememberCoroutineScope()

    val isListScrolled by remember(listState) {
        derivedStateOf {
            listState != null && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60)
        }
    }
    val showFloatingControls = headerState.isCollapsed || isListScrolled

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(headerState.nestedScrollConnection)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        headerState.headerHeightPx = placeable.height
                        val visibleH = headerState.visibleHeightPx
                        layout(placeable.width, visibleH) {
                            val yOffset = headerState.offsetPx.roundToInt()
                            placeable.placeRelative(0, yOffset)
                        }
                    }
                    .onSizeChanged { size ->
                        if (size.height > 0 && headerState.headerHeightPx == 0) {
                            headerState.headerHeightPx = size.height
                        }
                    }
                    .testTag("collapsing_header_slot")
            ) {
                header()
            }

            content(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }

        AnimatedVisibility(
            visible = showFloatingControls,
            enter = if (animationsEnabled) fadeIn() + scaleIn(initialScale = 0.85f) else EnterTransition.None,
            exit = if (animationsEnabled) fadeOut() + scaleOut(targetScale = 0.85f) else ExitTransition.None,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSearchAction != null) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, semantic.divider),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                headerState.expand()
                                onSearchAction()
                            }
                            .testTag(searchTag)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = colors.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                if (listState != null) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, semantic.divider),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                headerState.expand()
                                coroutineScope.launch {
                                    if (animationsEnabled) {
                                        listState.animateScrollToItem(0)
                                    } else {
                                        listState.scrollToItem(0)
                                    }
                                }
                            }
                            .testTag(topTag)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Back to top",
                                tint = colors.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
