package com.grappim.kit.uikit.widgets.drawer

import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.grappim.kit.uikit.NativeText
import kotlinx.collections.immutable.ImmutableList

/** Which navigation chrome [AdaptiveNavigationWidget] shows around its content. */
enum class AdaptiveNavigationType {
    /** [DrawerWidget]'s modal drawer, opened from the caller's menu button or an edge swipe. */
    ModalDrawer,

    /** [NavigationSuiteWidget]'s collapsed expandable wide rail. */
    Rail,

    /** No navigation chrome: [content] fills the window. */
    None
}

/**
 * [DrawerWidget] and [NavigationSuiteWidget] in one, for an app that switches between them as the
 * window size changes. Unlike calling those two from separate branches, [content] stays at one
 * composition position for every [navigationType]. That keeps its `rememberSaveable` state (scroll
 * positions, typed text, a navigation back stack) when the window crosses the breakpoint. On Android
 * such a change usually recreates the activity and restores state by composition position, so with
 * two separate widgets the restored state is never found.
 *
 * The modal drawer is always composed, closed, with gestures off unless [navigationType] is
 * [AdaptiveNavigationType.ModalDrawer]; switching away from that type closes it.
 *
 * @param drawerGesturesEnabled edge-swipe gestures in [AdaptiveNavigationType.ModalDrawer] mode.
 */
@Composable
fun <T> AdaptiveNavigationWidget(
    navigationType: AdaptiveNavigationType,
    drawerItems: ImmutableList<DrawerItem<T>>,
    currentTopLevelDestination: T?,
    onDrawerItemClick: (T) -> Unit,
    drawerState: DrawerState,
    drawerHeaderTitle: NativeText,
    expandRailContentDescription: NativeText,
    collapseRailContentDescription: NativeText,
    modifier: Modifier = Modifier,
    drawerGesturesEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val isModalDrawer = navigationType == AdaptiveNavigationType.ModalDrawer
    LaunchedEffect(isModalDrawer) {
        if (!isModalDrawer) drawerState.snapTo(DrawerValue.Closed)
    }

    ModalNavigationDrawer(
        modifier = modifier,
        gesturesEnabled = isModalDrawer && drawerGesturesEnabled,
        drawerState = drawerState,
        drawerContent = {
            DrawerSheet(
                drawerItems = drawerItems,
                currentTopLevelDestination = currentTopLevelDestination,
                onDrawerItemClick = onDrawerItemClick,
                drawerState = drawerState,
                headerTitle = drawerHeaderTitle
            )
        }
    ) {
        ExpandableRailScaffold(
            showRail = navigationType == AdaptiveNavigationType.Rail,
            destinations = flattenForNavigationSuite(drawerItems),
            currentTopLevelDestination = currentTopLevelDestination,
            onDrawerItemClick = onDrawerItemClick,
            layoutType = NavigationSuiteType.WideNavigationRailCollapsed,
            expandRailContentDescription = expandRailContentDescription,
            collapseRailContentDescription = collapseRailContentDescription,
            modifier = Modifier,
            content = content
        )
    }
}
