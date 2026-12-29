package io.github.nikarmo.automessages

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.nikarmo.automessages.data.AppUpdateInfo
import io.github.nikarmo.automessages.data.AppUpdateState
import io.github.nikarmo.automessages.data.AppUpdater
import io.github.nikarmo.automessages.ui.UpdateNotice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pl-w411dp-h914dp")
class UpdateNoticeTest {
    @get:Rule val screen = createComposeRule()

    private val app get() = Phone.context.applicationContext as Application
    private val new = AppUpdateInfo(120, "0.2.1+b20", "https://nikarmo.github.io/Auto-Messages/AutoMessages-120.apk")

    @After fun reset() { AppUpdater._state.value = AppUpdateState() }

    private fun installedBy(installer: String?) = shadowOf(app.packageManager).setInstallSourceInfo(app.packageName, installer, installer)

    @Test fun onlyAnInstallationAsIfFromGooglePlayIsWarnedAbout() {
        installedBy("com.android.vending")
        assertTrue(AppUpdater.isFromPlayStore(app))
        for (other in listOf("com.google.android.packageinstaller", "com.sec.android.app.myfiles", null)) {
            installedBy(other)
            assertFalse(AppUpdater.isFromPlayStore(app))
        }
    }

    @Test fun theWarningOffersTheFileForAAEnabler() {
        AppUpdater._state.value = AppUpdateState(new, mayLeaveAndroidAuto = true)
        screen.setContent { UpdateNotice() }
        screen.onNodeWithText("AAEnabler", substring = true).assertExists()
        screen.onNodeWithText("Aktualizuj").assertExists()
        screen.onAllNodesWithText("Pobierz APK").onFirst().performClick()
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals(new.apkUrl, opened.dataString)
    }

    @Test fun othersSeeOnlyTheUpdateButton() {
        AppUpdater._state.value = AppUpdateState(new)
        screen.setContent { UpdateNotice() }
        screen.onNodeWithText("Aktualizuj").assertExists()
        screen.onAllNodesWithText("AAEnabler", substring = true).assertCountEquals(0)
        screen.onAllNodesWithText("Pobierz APK").assertCountEquals(0)
    }
}
