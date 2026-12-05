package com.grappim.kit.uikit.widgets.drawer

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.grappim.kit.uikit.NativeText
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test

/**
 * Asserts the JVM (desktop) Compose runtime's behaviour. The save-and-restore below stands in for an
 * Android activity recreation, where the window-size change happens between the save and the restore.
 */
@OptIn(ExperimentalTestApi::class)
class AdaptiveNavigationWidgetTest {

    private val items = persistentListOf<DrawerItem<String>>(
        DrawerItem.Destination(
            destination = "home",
            label = NativeText.Simple("Home"),
            icon = IconSource.Vector(Icons.Filled.Menu)
        )
    )

    @Test
    fun `content saveable state survives a restore under every other navigation type`() {
        AdaptiveNavigationType.entries.forEach { savedUnder ->
            AdaptiveNavigationType.entries.filter { it != savedUnder }.forEach { restoredUnder ->
                assertStateSurvives(savedUnder, restoredUnder)
            }
        }
    }

    private fun assertStateSurvives(savedUnder: AdaptiveNavigationType, restoredUnder: AdaptiveNavigationType) =
        runComposeUiTest {
            // Plain vars, not snapshot state: changing them must not recompose before the save.
            var navigationType = savedUnder
            var restoredValues: Map<String, List<Any?>>? = null
            var registry: SaveableStateRegistry? = null
            var isShown by mutableStateOf(true)

            setContent {
                if (isShown) {
                    val activityRegistry = remember { SaveableStateRegistry(restoredValues) { true } }
                    registry = activityRegistry
                    CompositionLocalProvider(LocalSaveableStateRegistry provides activityRegistry) {
                        AdaptiveNavigationWidget(
                            navigationType = navigationType,
                            drawerItems = items,
                            currentTopLevelDestination = "home",
                            onDrawerItemClick = {},
                            drawerState = rememberDrawerState(DrawerValue.Closed),
                            drawerHeaderTitle = NativeText.Simple("App"),
                            expandRailContentDescription = NativeText.Simple("Expand"),
                            collapseRailContentDescription = NativeText.Simple("Collapse")
                        ) {
                            var count by rememberSaveable { mutableIntStateOf(0) }
                            Text(text = "count $count", modifier = Modifier.clickable { count++ })
                        }
                    }
                }
            }

            onNodeWithText("count 0").performClick()
            onNodeWithText("count 1").assertExists()

            // Emulates an activity recreation whose new window gets a different navigation type.
            runOnIdle { restoredValues = registry!!.performSave() }
            isShown = false
            waitForIdle()
            navigationType = restoredUnder
            isShown = true
            waitForIdle()

            onNodeWithText("count 1").assertExists("$savedUnder -> $restoredUnder lost the saved count")
        }
}
