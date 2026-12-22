package com.utau.otomobile

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.utau.otomobile.platform.AndroidPlatformIo
import com.utau.otomobile.platform.AppEnvironment
import com.utau.otomobile.platform.BackController
import com.utau.otomobile.ui.UtauOtoApp
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var platformIo: AndroidPlatformIo
    private val backController = BackController()
    private var themeMode: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenOrientation()
        platformIo = AndroidPlatformIo(this)
        applySystemBars()
        setContent {
            val env = remember { AppEnvironment(File(filesDir, "utau-studio"), platformIo) }
            val harmonyFontFamily = remember {
                FontFamily(
                    Font(R.font.harmonyos_sans_sc_regular, FontWeight.Normal),
                    Font(R.font.harmonyos_sans_sc_medium, FontWeight.Medium),
                    Font(R.font.harmonyos_sans_sc_bold, FontWeight.Bold),
                )
            }
            BackHandler(enabled = true) {
                if (backController.onBack?.invoke() != true) finish()
            }
            val brandIcon = remember {
                BitmapPainter(BitmapFactory.decodeResource(resources, R.drawable.ic_launcher_brand).asImageBitmap())
            }
            UtauOtoApp(env = env, backController = backController, fontFamily = harmonyFontFamily, brandIcon = brandIcon)
        }
    }

    fun applyThemeMode(mode: Int) {
        themeMode = mode
        applySystemBars()
    }

    private fun applySystemBars() {
        val dark = when (themeMode) {
            1 -> false
            2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val style = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyScreenOrientation()
        applySystemBars()
    }

    /** Phones stay locked to portrait; tablets / large screens may rotate freely. */
    private fun applyScreenOrientation() {
        val largeScreen = resources.configuration.smallestScreenWidthDp >= 600
        val desired = if (largeScreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (requestedOrientation != desired) requestedOrientation = desired
    }

    override fun onDestroy() {
        if (::platformIo.isInitialized) platformIo.audio.stop()
        super.onDestroy()
    }
}