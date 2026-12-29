package io.github.nikarmo.automessages

import android.graphics.Color
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.nikarmo.automessages.Phone.DISCORD
import io.github.nikarmo.automessages.data.Settings
import io.github.nikarmo.automessages.ui.Access
import io.github.nikarmo.automessages.ui.Root
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pl-w411dp-h914dp")
class MainPageTest {
    @get:Rule val screen = createComposeRule()

    @Before fun open() {
        Phone.install(DISCORD, "Discord", Color.BLUE)
        Settings.choose(DISCORD, true)
        screen.setContent {
            val settings by Settings.state.collectAsState()
            Root(settings, Access(read = true, post = true), connected = false)
        }
    }

    @After fun reset() {
        Settings.choose(DISCORD, false)
        Phone.reset()
    }

    @Test fun theSwitchTurnsTheAppOffAndOnAndLeavesItOnTheList() {
        val switch = screen.onNodeWithContentDescription("Discord")
        switch.assertIsOn().performClick()
        switch.assertIsOff()
        assertEquals(emptySet<String>(), Settings.state.value.chosen)
        Settings.init(Phone.context)
        assertEquals(setOf(DISCORD), Settings.state.value.paused)
        switch.performClick()
        switch.assertIsOn()
        assertEquals(setOf(DISCORD), Settings.state.value.chosen)
    }

    @Test fun aTapOnTheNameOpensTheSettingsOfTheApp() {
        screen.onNodeWithText("Discord").performClick()
        screen.onNodeWithText("Pomijaj grupy").performClick()
        assertEquals(true, Settings.state.value.rules(DISCORD).noGroups)
        assertEquals(setOf(DISCORD), Settings.state.value.chosen)
    }

    @Test fun anAppThatIsOffCanBeRemoved() {
        screen.onNodeWithContentDescription("Discord").performClick()
        screen.onNodeWithText("Discord").performClick()
        screen.onNodeWithText("Usuń z listy").performScrollTo().performClick()
        screen.onNodeWithText("Discord").assertDoesNotExist()
        assertEquals(emptySet<String>(), Settings.state.value.paused)
    }
}
