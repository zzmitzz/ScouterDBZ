package com.dragonball.scouter.camera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.ui.screens.HomeScreen
import com.dragonball.scouter.camera.ui.screens.RadarScreen
import com.dragonball.scouter.camera.ui.screens.ScouterScreen
import com.dragonball.scouter.camera.ui.screens.SettingsScreen
import com.dragonball.scouter.camera.ui.screens.WelcomeScreen
import com.dragonball.scouter.camera.ui.screens.WishScreen
import com.dragonball.scouter.camera.ui.theme.Ink
import com.dragonball.scouter.camera.ui.theme.ScouterDBZTheme

/** Every screen in the app. Navigation is a plain back stack, no library. */
sealed class Screen {
    data object Welcome : Screen()
    data object Home : Screen()
    /** The scouter. `powerUp` opens on the front camera with the Saiyan hair filter. */
    data class Scouter(val powerUp: Boolean = false) : Screen()
    data object Radar : Screen()
    data class Wish(val region: String, val cycle: String) : Screen()
    data object Settings : Screen()
}

object Nav {
    val stack = mutableStateListOf<Screen>()
    val current: Screen get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { stack.clear(); stack.add(s) }
    /** Pop back to Home, dropping everything above it. */
    fun home() { replace(Screen.Home) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Game.init(this)
        if (Nav.stack.isEmpty()) Nav.push(if (Game.current.settings.onboardingDone) Screen.Home else Screen.Welcome)
        setContent { ScouterDBZTheme { AppRoot() } }
    }
}

@Composable
fun AppRoot() {
    val state by Game.state.collectAsState()
    val screen = Nav.current
    BackHandler(enabled = Nav.stack.size > 1) { Nav.pop() }
    Box(Modifier.fillMaxSize().background(Ink)) {
        when (screen) {
            Screen.Welcome -> WelcomeScreen(onDone = { Game.completeOnboarding(); Nav.home() })
            Screen.Home -> HomeScreen(state)
            is Screen.Scouter -> ScouterScreen(startPowerUp = screen.powerUp)
            Screen.Radar -> RadarScreen()
            is Screen.Wish -> WishScreen(region = screen.region, cycle = screen.cycle)
            Screen.Settings -> SettingsScreen(state)
        }
    }
}
