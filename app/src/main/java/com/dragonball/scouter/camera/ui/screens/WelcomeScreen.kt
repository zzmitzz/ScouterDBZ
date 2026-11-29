package com.dragonball.scouter.camera.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.ui.components.SaiyanTitle
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SpaceBrush

/** First launch: one page, three lines, one button. Permissions are asked when a feature needs them. */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    Box(Modifier.fillMaxSize().background(SpaceBrush)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(Modifier.widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(2.4f)) { drawScouterIllustration() }
                Spacer(Modifier.height(12.dp))
                SaiyanTitle("SCOUTER", fontSize = 48.sp)
                Spacer(Modifier.height(18.dp))
                Line("1", "Point the scouter at a friend to read their power level.")
                Line("2", "Flip to the selfie camera and scream to go Super Saiyan.")
                Line("3", "Use the Dragon Radar to find seven Dragon Balls.")
                Spacer(Modifier.height(14.dp))
                Text(
                    "Just for fun: the numbers are made up. Camera, mic and location stay on this phone and are never uploaded. " +
                        "Only scan people who are okay with it, and watch where you walk.",
                    color = Mist.copy(alpha = 0.8f), fontSize = 13.sp
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GiOrange, contentColor = Navy)
                ) { Text("I'M 13 OR OLDER · LET'S GO", fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 1.sp) }
            }
        }
    }
}

@Composable
private fun Line(n: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(n, color = SaiyanGold, fontFamily = Bangers, fontSize = 26.sp, modifier = Modifier.width(28.dp))
        Text(text, color = Cream, fontSize = 15.sp)
    }
}
