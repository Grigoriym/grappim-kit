package com.grappim.kit.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Serializable
private data object HomeScreen : NavKey

@Serializable
private data object SettingsScreen : NavKey

private class ScreenViewModel : ViewModel() {
    var isCleared = false
        private set

    override fun onCleared() {
        isCleared = true
    }
}

/** One activity instance: its lifecycle ends at [destroy], as an activity's does on recreation. */
private class FakeActivity : LifecycleOwner {
    override val lifecycle = LifecycleRegistry.createUnsafe(this).apply {
        currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        lifecycle.currentState = Lifecycle.State.DESTROYED
    }
}

/**
 * Drives the save-and-restore by hand (`StateRestorationTester` throws on skiko), the same way
 * uikit's `AdaptiveNavigationWidgetTest` does. [hostOwner] stands in for the activity's retained
 * `ViewModelStore`, which outlives a configuration-change recreation; [activity] is replaced on each
 * recreation and is DESTROYED before the old composition is disposed — that is what tells
 * `rememberViewModelStoreProvider` the disposal is a recreation, not the screen going away.
 */
@OptIn(ExperimentalTestApi::class)
class NavigationStateRestoreTest {

    private val configuration = SavedStateConfiguration {
        serializersModule = SerializersModule {
            polymorphic(NavKey::class) {
                subclass(HomeScreen::class)
                subclass(SettingsScreen::class)
            }
        }
    }

    private val hostOwner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private var navigator: Navigator? = null
    private val viewModels = mutableMapOf<NavKey, ScreenViewModel>()
    private var restoredValues: Map<String, List<Any?>>? = null
    private var registry: SaveableStateRegistry? = null
    private var activity = FakeActivity()
    private var isShown by mutableStateOf(true)

    private fun ComposeUiTest.showNavHost() {
        setContent {
            if (isShown) {
                val activityRegistry = remember { SaveableStateRegistry(restoredValues) { true } }
                registry = activityRegistry
                CompositionLocalProvider(
                    LocalSaveableStateRegistry provides activityRegistry,
                    LocalViewModelStoreOwner provides hostOwner,
                    LocalLifecycleOwner provides activity
                ) {
                    val state = rememberNavigationState(
                        startKey = HomeScreen,
                        topLevelKeys = setOf(HomeScreen, SettingsScreen),
                        configuration = configuration
                    )
                    navigator = remember(state) { Navigator(state) }
                    val entries = state.toEntries { key ->
                        NavEntry(key) {
                            viewModels[key] = viewModel { ScreenViewModel() }
                            var count by rememberSaveable { mutableIntStateOf(0) }
                            BasicText(text = "count $count", modifier = Modifier.clickable { count++ })
                        }
                    }
                    entries.last().Content()
                }
            }
        }
    }

    /** An activity recreation: save, drop the composition, recompose against the saved values. */
    private fun ComposeUiTest.recreate() {
        runOnIdle { restoredValues = registry!!.performSave() }
        activity.destroy()
        isShown = false
        waitForIdle()
        activity = FakeActivity()
        isShown = true
        waitForIdle()
    }

    @Test
    fun `resetGeneration, ViewModels and saveable state survive a recreation after resetTo`() = runComposeUiTest {
        showNavHost()
        runOnIdle { navigator!!.resetTo(HomeScreen) }
        waitForIdle()
        onNodeWithText("count 0").performClick()
        onNodeWithText("count 1").assertExists()
        val viewModelBefore = viewModels.getValue(HomeScreen)
        assertEquals(1, navigator!!.state.resetGeneration)

        recreate()

        assertEquals(1, navigator!!.state.resetGeneration)
        onNodeWithText("count 1").assertExists("saveable state was lost across the recreation")
        assertSame(viewModelBefore, viewModels.getValue(HomeScreen))
        assertFalse(viewModelBefore.isCleared)
    }

    @Test
    fun `resetTo frees the ViewModelStore and saveable state of the entry on screen`() = runComposeUiTest {
        showNavHost()
        onNodeWithText("count 0").performClick()
        val viewModelBefore = viewModels.getValue(HomeScreen)

        runOnIdle { navigator!!.resetTo(HomeScreen) }
        waitForIdle()

        assertTrue(viewModelBefore.isCleared)
        assertNotSame(viewModelBefore, viewModels.getValue(HomeScreen))
        onNodeWithText("count 0").assertExists("saveable state should be wiped by resetTo")
    }
}
