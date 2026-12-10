package com.nikhil914.cashback.app

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.nikhil914.cashback.app.screens.DesignGalleryScreen
import com.nikhil914.cashback.app.ui.CashbackTheme
import com.nikhil914.cashback.app.ui.ThemeMode
import com.nikhil914.cashback.app.ui.design.Cb
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h3600dp-xhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, mode: ThemeMode, content: @Composable () -> Unit) {
        compose.setContent {
            CashbackTheme(mode = mode) {
                Surface(color = Cb.colors.background) { Box { content() } }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/${name}_${mode.name.lowercase()}.png")
    }

    @Test
    fun galleryDark() = shot("gallery", ThemeMode.DARK) { DesignGalleryScreen() }

    @Test
    fun galleryLight() = shot("gallery", ThemeMode.LIGHT) { DesignGalleryScreen() }
}
