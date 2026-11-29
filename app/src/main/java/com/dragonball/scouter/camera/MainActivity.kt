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
import com.dragonball.scouter.camera.ui.screens.FightScreen
import com.dragonball.scouter.camera.ui.screens.HomeScreen
import com.dragonball.scouter.camera.ui.screens.OnboardingScreen
import com.dragonball.scouter.camera.ui.screens.RadarScreen
import com.dragonball.scouter.camera.ui.screens.ScouterScreen
import com.dragonball.scouter.camera.ui.screens.SettingsScreen
import com.dragonball.scouter.camera.ui.screens.WarriorScreen
import com.dragonball.scouter.camera.ui.screens.WishScreen
import com.dragonball.scouter.camera.ui.theme.Ink
import com.dragonball.scouter.camera.ui.theme.ScouterDBZTheme
import com.dragonball.scouter.camera.widget.BpWidget

/** Every screen in the app. Navigation is a plain back stack, no library. */
sealed class Screen {
    data object Onboarding : Screen()
    data object Home : Screen()
    /** The lens. `mirror` opens with the scouter off (front camera, transformations). */
    data class Scouter(val mirror: Boolean = false) : Screen()
    /** A fight against a scanned target with the given estimated power. `friendName` is set for a code duel. */
    data class Fight(val targetPower: Double, val friendName: String? = null, val friendBp: Double = 0.0) : Screen()
    data object Radar : Screen()
    data class Wish(val region: String, val cycle: String) : Screen()
    data object Warrior : Screen()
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
        if (Nav.stack.isEmpty()) Nav.push(if (Game.current.settings.onboardingDone) Screen.Home else Screen.Onboarding)
        setContent { ScouterDBZTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        Game.startSession()
        Game.touchClock()
    }

    override fun onPause() {
        super.onPause()
        BpWidget.updateAll(this)
    }
}

@Composable
fun AppRoot() {
    val state by Game.state.collectAsState()
    val screen = Nav.current
    BackHandler(enabled = Nav.stack.size > 1) { Nav.pop() }
    Box(Modifier.fillMaxSize().background(Ink)) {
        when (screen) {
            Screen.Onboarding -> OnboardingScreen(onDone = { Nav.home() })
            Screen.Home -> HomeScreen(state)
            is Screen.Scouter -> ScouterScreen(startInMirror = screen.mirror)
            is Screen.Fight -> FightScreen(targetPower = screen.targetPower, friendName = screen.friendName, friendBp = screen.friendBp)
            Screen.Radar -> RadarScreen()
            is Screen.Wish -> WishScreen(region = screen.region, cycle = screen.cycle)
            Screen.Warrior -> WarriorScreen(state)
            Screen.Settings -> SettingsScreen(state)
        }
    }
}
