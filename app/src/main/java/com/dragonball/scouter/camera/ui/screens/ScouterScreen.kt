package com.dragonball.scouter.camera.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import android.os.Build
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dragonball.scouter.camera.AuraApp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.power.AudioAnalyzer
import com.dragonball.scouter.camera.power.FaceAnalyzer
import com.dragonball.scouter.camera.power.PowerEngine
import com.dragonball.scouter.camera.sensors.Tilt
import com.dragonball.scouter.camera.sensors.rememberTilt
import com.dragonball.scouter.camera.ui.components.GlyphNumber
import com.dragonball.scouter.camera.ui.components.formatBp
import com.dragonball.scouter.camera.ui.components.formatPower
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.GiOrangeDeep
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.NavyLine
import com.dragonball.scouter.camera.ui.theme.NavyPanel
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.ReticleRed
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SaiyanSans
import com.dragonball.scouter.camera.ui.theme.ScouterGreen
import com.dragonball.scouter.camera.ui.theme.ScouterScript
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import com.dragonball.scouter.camera.ui.theme.StarRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.math.sin

private fun isGranted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

/** HUD text colour for the current lens: scouter green, red for the wish lens, gold in Mirror mode. */
private val LocalHud = compositionLocalOf { ScouterGreen }

/**
 * The Scouter lens. Scouter on: tinted lens, reticle lock-on, power level readout, lens crack.
 * Scouter off (mirror): front camera, clean view with transformation effects anchored to the face.
 * Camera frames and microphone audio are analyzed on the phone and dropped; nothing is uploaded.
 */
@Composable
fun ScouterScreen(startInMirror: Boolean) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var camGranted by remember { mutableStateOf(isGranted(context, Manifest.permission.CAMERA)) }
    var micGranted by remember { mutableStateOf(isGranted(context, Manifest.permission.RECORD_AUDIO)) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        camGranted = result[Manifest.permission.CAMERA] == true || isGranted(context, Manifest.permission.CAMERA)
        micGranted = result[Manifest.permission.RECORD_AUDIO] == true || isGranted(context, Manifest.permission.RECORD_AUDIO)
        asked = true
    }
    // Re-check when returning from system settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                camGranted = isGranted(context, Manifest.permission.CAMERA)
                micGranted = isGranted(context, Manifest.permission.RECORD_AUDIO)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val ask: () -> Unit = { launcher.launch(PERMISSIONS) }

    Box(Modifier.fillMaxSize().background(Navy)) {
        when {
            camGranted -> ScouterContent(startInMirror, micGranted, onAskMic = ask)
            !asked -> PermissionReason(onAllow = ask)
            else -> PermissionDenied(
                onRetry = ask,
                onSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun PermissionReason(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(R.drawable.gi_crystal_ball), contentDescription = null, tint = GiOrange, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text("The scouter needs your camera and mic", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, color = Cream)
        Spacer(Modifier.height(12.dp))
        Text(
            "The camera finds a face so the reticle can lock on. The microphone hears how loud and long you power up. " +
                "Both are read on this phone frame by frame and thrown away. Nothing is recorded, stored or uploaded.",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = Mist
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "No mic? You can still hold the number to charge.",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) { Text("Allow camera and mic") }
        TextButton(onClick = { Nav.pop() }) { Text("Not now") }
    }
}

@Composable
private fun PermissionDenied(onRetry: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NavyPanel)
                .border(1.dp, NavyLine, RoundedCornerShape(14.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Scouter is dark", style = MaterialTheme.typography.titleLarge, color = GiOrange)
            Spacer(Modifier.height(8.dp))
            Text(
                "Without the camera the scouter has nothing to look at. That is okay: you can try again, " +
                    "or turn it on later in system settings.",
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Open settings") }
            TextButton(onClick = { Nav.pop() }) { Text("Back") }
        }
    }
}

@Composable
private fun ScouterContent(startInMirror: Boolean, micGranted: Boolean, onAskMic: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as AuraApp
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density
    val gs by Game.state.collectAsState()
    val tilt = rememberTilt()

    var scouterOn by remember { mutableStateOf(!startInMirror) }
    var useFront by remember { mutableStateOf(startInMirror) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val banner = remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var snapMsg by remember { mutableStateOf<String?>(null) }
    var showHoldHint by remember { mutableStateOf(true) }

    val engine = remember {
        PowerEngine(Game.config.power).apply {
            calibrate(Game.current.settings.calibratedQuietDb, Game.current.settings.calibratedLoudDb)
        }
    }
    val audio = remember { AudioAnalyzer(context.applicationContext).apply { quietDb = engine.quietDb } }
    val sim = remember {
        ScouterSim(engine, density).also { s ->
            s.dailyFired = Game.dailyChallengeDone()
            s.onLock = { Synth.lockOn(); app.haptics.lockOn() }
            s.onCrack = {
                Synth.glitch()
                app.haptics.thud()
                Game.recordCrack()
                Game.recordPowerPeak(s.peak, s.bestSustain)
            }
            s.onOver9000 = { Synth.glitch() }
            s.onTierRise = { Synth.roar(); app.haptics.thud(); Game.recordTransformation() }
            s.onDaily = {
                if (!Game.dailyChallengeDone()) {
                    val gain = Game.completeDailyChallenge()
                    banner.value = "Daily training complete +${formatBp(gain)} BP"
                }
            }
            s.onRumble = { app.haptics.pulse(60, 140) }
        }
    }
    val targetMode = scouterOn && !useFront
    SideEffect {
        sim.scouterOn = scouterOn
        sim.targetMode = targetMode
        sim.capturing = capturing
        sim.hideFace = gs.settings.hideFacesInShares
    }
    val redLens = gs.warrior.lensSkin == "wish"
    val hud = if (scouterOn) hudColorFor(redLens) else SaiyanGold
    val latin = gs.settings.latinDigits

    // ---------- Audio ----------
    DisposableEffect(Unit) {
        onDispose {
            audio.stop()
            if (sim.peak > 0.0) Game.recordPowerPeak(sim.peak, sim.bestSustain)
        }
    }
    LaunchedEffect(micGranted) { if (micGranted) audio.start() }

    // ---------- Camera ----------
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // TextureView-backed so PixelCopy of the window includes the camera image.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }
    val analyzer = remember(useFront) { FaceAnalyzer(mirrored = useFront) }
    val analyzerRef = rememberUpdatedState(analyzer)

    DisposableEffect(useFront, lifecycleOwner) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null
        val future = runCatching { ProcessCameraProvider.getInstance(context) }.getOrNull()
        if (future == null) cameraError = "Camera service is not available on this device."
        future?.addListener({
            if (disposed) return@addListener
            try {
                val p = future!!.get()
                provider = p
                val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                if (!p.hasCamera(selector)) {
                    cameraError = if (useFront) "No front camera found. Tap the lens to lock manually." else "No rear camera found. Flip back to the front camera."
                    return@addListener
                }
                val resolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
                val preview = Preview.Builder().setResolutionSelector(resolution).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                // Face contours need a face of about 200 px or more, so analyze at a higher resolution than the default 640x480.
                val analysisResolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(android.util.Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build()
                val a = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                a.setAnalyzer(analysisExecutor, analyzer)
                analysis = a
                p.unbindAll()
                p.bindToLifecycle(lifecycleOwner, selector, preview, a)
                cameraError = null
            } catch (e: Exception) {
                cameraError = "The camera could not start (${e.javaClass.simpleName}). Tap the lens to lock manually."
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            analysis?.clearAnalyzer()
            runCatching { provider?.unbindAll() }
            analyzer.close()
        }
    }

    // ---------- Frame loop ----------
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { now ->
                val an = analyzerRef.value
                sim.body = an.body.value
                sim.step(now, an.signal.value, audio.frame.value)
            }
        }
    }
    LaunchedEffect(Unit) { delay(7000); showHoldHint = false }
    LaunchedEffect(banner.value) { if (banner.value != null) { delay(3500); banner.value = null } }
    LaunchedEffect(snapMsg) { if (snapMsg != null) { delay(3000); snapMsg = null } }

    // ---------- Snapshot ----------
    LaunchedEffect(capturing) {
        if (!capturing) return@LaunchedEffect
        // Let the chrome-less frame (face mask and watermark) render first.
        withFrameNanos { }
        withFrameNanos { }
        val activity = context.findActivity()
        if (activity == null) {
            capturing = false
            snapMsg = "Snapshot is not available here."
            return@LaunchedEffect
        }
        captureWindowToPictures(activity) { uri ->
            capturing = false
            if (uri == null) {
                snapMsg = "Could not save the snapshot."
            } else {
                snapMsg = "Saved to Pictures/AuraScanner"
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { activity.startActivity(Intent.createChooser(send, "Share your scan")) }
            }
        }
    }

    val toggleScouter = {
        val on = !scouterOn
        scouterOn = on
        if (!on) useFront = true
        sim.resetLock()
        sim.clearCrack()
        app.haptics.click()
        Synth.beep(if (on) 1300.0 else 700.0, 60, 0.3)
    }

    CompositionLocalProvider(LocalHud provides hud) {
        BoxWithConstraints(
            Modifier.fillMaxSize().onSizeChanged { sim.w = it.width.toFloat(); sim.h = it.height.toFloat() }
        ) {
            val screenW = maxWidth
            val screenH = maxHeight
            val lensInsetX = screenW * 0.06f
            val lensInsetY = screenH * 0.08f

            // Layer 1: camera + every drawn effect in one canvas. Shakes as a whole.
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        sim.tick.longValue
                        translationX = sim.shakeX
                        translationY = sim.shakeY
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { p -> if (sim.scouterOn) { sim.requestManual(p); app.haptics.tick() } })
                    }
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                // Soft light: the body aura glow, blurred on Android 12+ so it reads as real light wrap.
                if (!scouterOn) {
                    val blurPx = with(LocalDensity.current) { 14.dp.toPx() }
                    Spacer(
                        Modifier.fillMaxSize()
                            .graphicsLayer {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    renderEffect = BlurEffect(blurPx, blurPx, TileMode.Decal)
                                }
                            }
                            .drawBehind {
                                sim.tick.longValue
                                drawMirrorGlowLayer(sim, Game.current.warrior.unlockedTier)
                            }
                    )
                }
                Spacer(
                    Modifier.fillMaxSize().drawWithCache {
                        val cache = buildLensCache(size, 26.dp.toPx(), 4.dp.toPx(), 1.dp.toPx())
                        onDrawBehind {
                            sim.tick.longValue
                            val tl = tilt.value
                            val off = Offset(tl.x * 8.dp.toPx(), tl.y * 8.dp.toPx())
                            if (sim.scouterOn) drawScouterLayer(sim, off, cache)
                            else drawMirrorLayer(sim, Game.current.warrior.unlockedTier)
                            drawFlashAndShock(sim)
                        }
                    }
                )
            }

            // Layer 2: lens readouts, moving with the lens.
            if (scouterOn) {
                Box(Modifier.fillMaxSize().parallax(tilt)) {
                    Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = lensInsetX + 14.dp, top = 58.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ScriptLine("SCOUTER")
                            Spacer(Modifier.width(6.dp))
                            HudLine("SCOUTER")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ScriptLine(if (targetMode) "TARGET" else "SELF")
                            Spacer(Modifier.width(6.dp))
                            HudLine(if (targetMode) "MODE: TARGET" else "MODE: SELF")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ScriptLine("DBZ1")
                            Spacer(Modifier.width(6.dp))
                            HudLine("LENS DBZ-1")
                        }
                        LockLine(sim)
                    }
                    TopRightReadouts(sim, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = lensInsetX + 18.dp, top = 58.dp))
                }
            } else {
                TierChip(sim, gs.warrior.unlockedTier, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp))
            }

            // Camera problem message.
            val err = cameraError
            if (err != null && !capturing) {
                Text(
                    err,
                    Modifier.align(Alignment.Center).padding(horizontal = 40.dp).offset(y = (-140).dp)
                        .clip(RoundedCornerShape(12.dp)).background(NavyPanel.copy(alpha = 0.92f))
                        .border(1.dp, GiOrange, RoundedCornerShape(12.dp)).padding(14.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = Cream
                )
            }

            // Bottom: power level, status, actions.
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .then(if (scouterOn) Modifier.parallax(tilt).padding(bottom = lensInsetY + 10.dp) else Modifier.navigationBarsPadding().padding(bottom = 20.dp))
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (scouterOn) {
                    if (sim.showManualHint) HintText("Tap to lock manually")
                    if (sim.manualLocked) HudLine("MANUAL LOCK", lockColor())
                    if (sim.locked) HudLine("POWER LEVEL")
                    PowerDisplay(
                        sim, latin = latin, showNumber = sim.locked,
                        maxWidth = screenW - lensInsetX * 2 - 48.dp, digitHeight = 54.dp,
                        onPress = { app.haptics.tick() }
                    )
                    if (sim.locked) StatusLine(sim, targetMode)
                } else {
                    HudLine("POWER LEVEL")
                    PowerDisplay(
                        sim, latin = latin, showNumber = true,
                        maxWidth = screenW - 48.dp, digitHeight = 34.dp,
                        onPress = { app.haptics.tick() }
                    )
                    StatusLine(sim, false)
                }
                if (showHoldHint || !micGranted) HintText("hold number to charge")
                if (!capturing) {
                    if (targetMode && sim.locked) {
                        Spacer(Modifier.height(8.dp))
                        if (Game.canFight()) {
                            DbPill(
                                text = "FIGHT · PL ${formatBp(gs.warrior.bp)} vs ${formatPower(sim.estimateUi)}",
                                icon = R.drawable.gi_fist,
                                background = GiOrange, border = GiOrangeDeep, content = Navy,
                                onClick = {
                                    Game.recordScan()
                                    Nav.push(Screen.Fight(targetPower = sim.estimateUi))
                                }
                            )
                        } else {
                            DbPill(
                                text = "NO STAMINA · REST TO FIGHT AGAIN",
                                icon = R.drawable.gi_fist,
                                background = NavyPanel, border = NavyLine, content = Mist.copy(alpha = 0.7f),
                                onClick = null
                            )
                        }
                    }
                    if (scouterOn && !targetMode && sim.crackedUi) {
                        Spacer(Modifier.height(8.dp))
                        DbPill(
                            text = "SAVE SNAPSHOT",
                            icon = R.drawable.gi_spiky_explosion,
                            background = NavyPanel, border = GiOrange, content = SaiyanGold,
                            onClick = { capturing = true }
                        )
                    }
                }
            }

            // Side module (earpiece): toggles the scouter.
            Earpiece(scouterOn, Modifier.align(Alignment.CenterEnd), onClick = toggleScouter)

            // Top bar.
            if (!capturing) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudButton("‹", "Back") { Nav.pop() }
                    Spacer(Modifier.width(8.dp))
                    ModeChip(
                        when {
                            !scouterOn -> "MIRROR"
                            targetMode -> "SCOUTER · TARGET"
                            else -> "SCOUTER · SELF"
                        }
                    )
                    Spacer(Modifier.weight(1f))
                    if (!micGranted) {
                        HudButton("MIC OFF", "Enable microphone") { onAskMic() }
                        Spacer(Modifier.width(8.dp))
                    }
                    HudButton("⇄", "Flip camera") {
                        useFront = !useFront
                        sim.resetLock()
                        app.haptics.click()
                    }
                }
            }

            // Banners.
            val bannerText = banner.value ?: snapMsg
            if (bannerText != null && !capturing) {
                Text(
                    bannerText,
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 110.dp, start = 32.dp, end = 32.dp)
                        .clip(RoundedCornerShape(12.dp)).background(NavyPanel.copy(alpha = 0.92f))
                        .border(1.5.dp, GiOrange, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                    color = SaiyanGold, fontFamily = Bangers, fontSize = 18.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center
                )
            }

            // Snapshot watermark: only present in the captured frame.
            if (capturing) {
                Text(
                    "SCOUTER DBZ",
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 14.dp),
                    color = SaiyanGold, fontFamily = SaiyanSans, fontSize = 28.sp,
                    style = TextStyle(shadow = Shadow(Navy, Offset(3f, 3f), 4f))
                )
            }
        }
    }

    // First scan of another person: one-time privacy notice.
    if (targetMode && !gs.settings.firstScanNoticeShown) {
        val accept = { Game.updateSettings { it.copy(firstScanNoticeShown = true) } }
        AlertDialog(
            onDismissRequest = { accept() },
            confirmButton = { TextButton(onClick = { accept() }) { Text("Got it") } },
            title = { Text("Before you scan someone") },
            text = { Text("Scans stay on this phone. No face images are stored or uploaded. Only scan people who are okay with it.") }
        )
    }
}

// ---------------------------------------------------------------- Pieces

private fun Modifier.parallax(tilt: State<Tilt>): Modifier = offset {
    val tl = tilt.value
    IntOffset((tl.x * 8.dp.toPx()).roundToInt(), (tl.y * 8.dp.toPx()).roundToInt())
}

private val HudStyleSize = 11.sp

/** Lock / alert colour that reads on the current lens (gold on the red lens). */
@Composable
private fun lockColor(): Color = if (LocalHud.current == RedHud) SaiyanGold else ReticleRed

@Composable
private fun HudLine(
    text: String,
    color: Color = LocalHud.current,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    fontSize: TextUnit = HudStyleSize
) {
    Text(text, modifier, color = color, fontFamily = Orbitron, fontSize = fontSize, letterSpacing = 1.sp, textAlign = align, maxLines = 1)
}

/** Scouter script line. The DBSScouter font only has 0-9 and A-Z, so pass uppercase letters and digits only. */
@Composable
private fun ScriptLine(text: String, color: Color = LocalHud.current) {
    Text(text, color = color.copy(alpha = 0.9f), fontFamily = ScouterScript, fontSize = 13.sp, maxLines = 1)
}

@Composable
private fun HintText(text: String) {
    Text(
        text,
        Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(Navy.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
        color = Mist, fontFamily = Orbitron, fontSize = 11.sp
    )
}

@Composable
private fun LockLine(sim: ScouterSim) {
    sim.slowTick.intValue
    val text = when (sim.phase) {
        LockPhase.Hunting -> if ((sim.t * 2f).toInt() % 2 == 0) "SEARCHING ·" else "SEARCHING ··"
        LockPhase.Contracting -> "ACQUIRING"
        LockPhase.Locked -> "LOCKED"
    }
    HudLine(text, if (sim.phase == LockPhase.Locked) lockColor() else LocalHud.current)
}

@Composable
private fun ReadoutRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HudLine(label, modifier = Modifier.width(64.dp))
        HudLine(value, modifier = Modifier.width(46.dp), align = TextAlign.End)
    }
}

@Composable
private fun TopRightReadouts(sim: ScouterSim, modifier: Modifier) {
    sim.slowTick.intValue
    val r = sim.reading
    val secs = sim.t.toInt()
    fun pct(v: Double) = "${(v * 100).roundToInt().coerceIn(0, 100)}%"
    Column(modifier, horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("●", color = if (secs % 2 == 0) ReticleRed else Color.Transparent, fontSize = HudStyleSize)
            Spacer(Modifier.width(4.dp))
            HudLine(String.format(Locale.US, "REC %02d:%02d", secs / 60, secs % 60))
        }
        ReadoutRow("KI", pct(r.ki))
        ReadoutRow("VOICE", pct(r.voice))
        ReadoutRow("FACE", pct(r.face))
        ReadoutRow("MOTION", pct(r.motion))
        ReadoutRow("FPS", sim.fps.roundToInt().toString())
    }
}

@Composable
private fun PowerDisplay(sim: ScouterSim, latin: Boolean, showNumber: Boolean, maxWidth: Dp, digitHeight: Dp, onPress: () -> Unit) {
    sim.tick.longValue
    val color = LocalHud.current
    Box(
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    sim.hold = true
                    onPress()
                    try { tryAwaitRelease() } finally { sim.hold = false }
                })
            }
            .semantics { contentDescription = "Power level reading. Press and hold to charge." }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!showNumber) {
            Text(
                if ((sim.t * 2f).toInt() % 2 == 0) "· · · SCANNING · · ·" else "  · · SCANNING · ·  ",
                color = color.copy(alpha = 0.8f), fontFamily = Orbitron, fontSize = 16.sp, maxLines = 1,
                modifier = Modifier.height(digitHeight).padding(top = digitHeight * 0.3f)
            )
        } else {
            val value = sim.displayed
            val glitch = if (sim.t < sim.glitchUntil) 0.8f else 0f
            val v = value.toLong().coerceAtLeast(0L)
            val n = v.toString().length
            // Conservative per-digit width (in digit heights) so long numbers shrink instead of wrapping.
            val perHeight = 0.8f * n + 0.1f
            val h = minOf(digitHeight, maxWidth / perHeight)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphNumber(v, h, color, Modifier.wrapContentWidth(unbounded = true), glitch = glitch, latin = latin)
                if (!latin) {
                    Text(
                        formatPower(value),
                        color = color.copy(alpha = 0.85f), fontFamily = Orbitron, fontSize = 12.sp, letterSpacing = 1.sp, maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLine(sim: ScouterSim, target: Boolean) {
    sim.slowTick.intValue
    val word = Game.config.statusFor(sim.displayed)
    val label = if (target) "ESTIMATED · ${word.uppercase()}" else word.uppercase()
    if (word.contains("9000")) {
        // The famous moment: big, pulsing, flashing red and gold.
        val flash = if ((sim.t * 6f).toInt() % 2 == 0) StarRed else SaiyanGold
        Text(
            label,
            Modifier.graphicsLayer {
                sim.tick.longValue
                val dt = sim.t - sim.over9000T
                val pop = if (dt in 0f..0.6f) 0.6f * (1f - dt / 0.6f) else 0f
                val s = 1f + pop + 0.06f * sin(sim.t * 12f)
                scaleX = s
                scaleY = s
            },
            color = flash, fontFamily = Bangers, fontSize = 34.sp, letterSpacing = 2.sp, maxLines = 1,
            style = TextStyle(shadow = Shadow(Navy, Offset(3f, 3f), 6f))
        )
    } else {
        Text(
            label,
            color = if (target) Mist else LocalHud.current,
            fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 2.sp, maxLines = 1,
            style = TextStyle(shadow = Shadow(Navy.copy(alpha = 0.8f), Offset(2f, 2f), 4f))
        )
    }
}

private fun tierTint(id: Int): Color = when {
    id >= 5 -> SsjBlue
    id >= 3 -> SaiyanGold
    id == 2 -> KaiokenRed
    else -> Cream
}

@Composable
private fun TierChip(sim: ScouterSim, unlockedTier: Int, modifier: Modifier) {
    val tierId = sim.tierUi
    val tier = Game.config.tiers.firstOrNull { it.id == tierId } ?: Game.config.tiers.first()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "FORM · ${tier.name.uppercase()}",
            Modifier.clip(RoundedCornerShape(20.dp)).background(NavyPanel.copy(alpha = 0.88f))
                .border(1.5.dp, GiOrange, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            color = tierTint(tier.id), fontFamily = Bangers, fontSize = 20.sp, letterSpacing = 1.5.sp, maxLines = 1
        )
        if (tier.id > unlockedTier) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Preview: earn ${tier.name} at ${formatBp(tier.unlockBp)} BP",
                Modifier.clip(RoundedCornerShape(8.dp)).background(Navy.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Mist, fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun ModeChip(text: String) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(20.dp)).background(NavyPanel.copy(alpha = 0.88f))
            .border(1.5.dp, GiOrange, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 5.dp),
        color = Cream, fontFamily = Bangers, fontSize = 17.sp, letterSpacing = 1.sp, maxLines = 1
    )
}

@Composable
private fun HudButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(NavyPanel.copy(alpha = 0.88f))
            .border(1.5.dp, GiOrange, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Cream, fontFamily = Bangers, fontSize = if (label.length <= 2) 24.sp else 16.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}

/** Dragon Ball action pill: icon + Bangers label. `onClick == null` draws it disabled. */
@Composable
private fun DbPill(text: String, icon: Int, background: Color, border: Color, content: Color, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(background).border(2.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = content, fontFamily = Bangers, fontSize = 20.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}

/** The cream plastic earpiece of a classic scouter, with its red light and gold trim. Tapping it puts the lens on or takes it off. */
@Composable
private fun Earpiece(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp, topEnd = 4.dp, bottomEnd = 4.dp)
    Box(
        modifier
            .size(width = 28.dp, height = 132.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color.White, Cream, Color(0xFFE0D2B8))))
            .border(1.dp, Color(0xFFA89878), shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (on) "Take the scouter off" else "Put the scouter on" }
    ) {
        // Red indicator light.
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(9.dp).clip(CircleShape)
                .background(if (on) StarRed else StarRed.copy(alpha = 0.3f))
                .border(1.dp, if (on) KaiokenRed else Color(0xFF9C8E74), CircleShape)
        )
        // Grill.
        Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { Box(Modifier.size(width = 13.dp, height = 2.dp).background(Color(0xFFADA084))) }
        }
        // Gold accent plate.
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(width = 14.dp, height = 18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFF2B0), SaiyanGold, GiOrange)))
                .border(1.dp, GiOrangeDeep, RoundedCornerShape(3.dp))
        )
    }
}
