package com.dragonball.scouter.camera.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.power.AudioAnalyzer
import com.dragonball.scouter.camera.power.FaceAnalyzer
import com.dragonball.scouter.camera.power.PowerEngine
import com.dragonball.scouter.camera.sensors.Tilt
import com.dragonball.scouter.camera.sensors.rememberTilt
import com.dragonball.scouter.camera.ui.components.GlyphNumber
import com.dragonball.scouter.camera.ui.components.formatPower
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.NavyLine
import com.dragonball.scouter.camera.ui.theme.NavyPanel
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.ReticleRed
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SaiyanSans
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

/** HUD text colour of the current lens. */
private val LocalHud = compositionLocalOf { Color(0xFF3CFF7A) }

/**
 * The scouter. SCAN: big lens, reticle locks onto a face and reads a stable power level.
 * POWER UP: selfie with 3D Saiyan hair and aura, charged by screaming.
 * Works in portrait and landscape. Camera frames and audio are analyzed on the phone and dropped.
 */
@Composable
fun ScouterScreen(startPowerUp: Boolean) {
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
    // The scouter follows the phone into landscape; the rest of the app stays portrait.
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
    val ask: () -> Unit = { launcher.launch(PERMISSIONS) }

    Box(Modifier.fillMaxSize().background(Navy)) {
        when {
            camGranted -> ScouterContent(startPowerUp, micGranted, onAskMic = ask)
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
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(R.drawable.gi_crystal_ball), contentDescription = null, tint = GiOrange, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text("The scouter needs your camera and mic", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, color = Cream)
        Spacer(Modifier.height(12.dp))
        Text(
            "The camera finds a face so the reticle can lock on. The microphone hears you scream to power up. " +
                "Both are read on this phone and thrown away. Nothing is recorded, stored or uploaded.",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = Mist
        )
        Spacer(Modifier.height(8.dp))
        Text("No mic? Hold the power number to charge.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = Mist)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) { Text("Allow camera and mic") }
        TextButton(onClick = { Nav.pop() }) { Text("Not now") }
    }
}

@Composable
private fun PermissionDenied(onRetry: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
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
                "Without the camera the scouter has nothing to look at. Try again, or turn it on later in system settings.",
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Open settings") }
            TextButton(onClick = { Nav.pop() }) { Text("Back") }
        }
    }
}

private fun surfaceRotation(context: Context): Int {
    val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    return dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
}

@Composable
private fun ScouterContent(startPowerUp: Boolean, micGranted: Boolean, onAskMic: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as AuraApp
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density
    val gs by Game.state.collectAsState()
    val tilt = rememberTilt()

    var mode by remember { mutableStateOf(if (startPowerUp) ScouterMode.POWER_UP else ScouterMode.SCAN) }
    var useFront by remember { mutableStateOf(startPowerUp) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val banner = remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(true) }
    var rotation by remember { mutableIntStateOf(surfaceRotation(context)) }

    val cfg = Game.config.power
    val engine = remember { PowerEngine(cfg) }
    val audio = remember { AudioAnalyzer(context.applicationContext, cfg.screamAboveFloorDb, cfg.screamRangeDb) }
    val sim = remember {
        ScouterSim(engine, density).also { s ->
            s.onLock = { Synth.lockOn(); app.haptics.lockOn(); Game.recordScan() }
            s.onCrack = {
                Synth.glitch()
                app.haptics.thud()
                Game.recordCrack()
                Game.recordPowerPeak(s.peak, s.bestSustain)
            }
            s.onOver9000 = { Synth.glitch(); app.haptics.thud() }
            s.onTierRise = { Synth.roar(); app.haptics.thud(); Game.recordTransformation() }
            s.onRumble = { app.haptics.pulse(60, 140) }
        }
    }
    SideEffect {
        sim.mode = mode
        sim.capturing = capturing
        sim.hideFace = gs.settings.hideFacesInShares
    }
    val redLens = gs.warrior.lensSkin == "wish"
    val hud = hudColorFor(redLens)
    val latin = gs.settings.latinDigits

    // ---------- Audio ----------
    DisposableEffect(Unit) {
        onDispose {
            audio.stop()
            if (sim.peak > 0.0) Game.recordPowerPeak(sim.peak, sim.bestSustain)
        }
    }
    LaunchedEffect(micGranted) { if (micGranted) audio.start() }

    // ---------- Display rotation (activity is not recreated on rotation) ----------
    DisposableEffect(Unit) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) { rotation = surfaceRotation(context) }
        }
        dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { dm.unregisterDisplayListener(listener) }
    }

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
    val useCases = remember { mutableStateOf<Pair<Preview, ImageAnalysis>?>(null) }

    DisposableEffect(useFront, lifecycleOwner) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null
        val future = runCatching { ProcessCameraProvider.getInstance(context) }.getOrNull()
        if (future == null) cameraError = "Camera service is not available on this device."
        future?.addListener({
            if (disposed) return@addListener
            try {
                val p = future.get()
                provider = p
                val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                if (!p.hasCamera(selector)) {
                    cameraError = if (useFront) "No front camera found." else "No rear camera found. Flip to the front camera."
                    return@addListener
                }
                val rot = surfaceRotation(context)
                val resolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
                val preview = Preview.Builder().setResolutionSelector(resolution).setTargetRotation(rot).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                // Face contours need a face of about 200 px or more, so analyze above the default 640x480.
                val analysisResolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(android.util.Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build()
                val a = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .setTargetRotation(rot)
                    .build()
                a.setAnalyzer(analysisExecutor, analyzer)
                analysis = a
                p.unbindAll()
                p.bindToLifecycle(lifecycleOwner, selector, preview, a)
                useCases.value = preview to a
                cameraError = null
            } catch (e: Exception) {
                cameraError = "The camera could not start (${e.javaClass.simpleName})."
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            useCases.value = null
            analysis?.clearAnalyzer()
            runCatching { provider?.unbindAll() }
            analyzer.close()
        }
    }
    // Keep the analysed image upright for the current display rotation, so face boxes line up in landscape.
    LaunchedEffect(rotation, useCases.value) {
        useCases.value?.let { (p, a) -> p.targetRotation = rotation; a.targetRotation = rotation }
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
    LaunchedEffect(mode) { showHint = true; delay(7000); showHint = false }
    LaunchedEffect(banner.value) { if (banner.value != null) { delay(3000); banner.value = null } }

    // ---------- Snapshot ----------
    LaunchedEffect(capturing) {
        if (!capturing) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val activity = context.findActivity()
        if (activity == null) {
            capturing = false
            banner.value = "Snapshot is not available here."
            return@LaunchedEffect
        }
        captureWindowToPictures(activity) { uri ->
            capturing = false
            if (uri == null) banner.value = "Could not save the snapshot."
            else {
                banner.value = "Saved to Pictures/Scouter"
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { activity.startActivity(Intent.createChooser(send, "Share your scan")) }
            }
        }
    }

    val switchMode: (ScouterMode) -> Unit = { m ->
        if (m != mode) {
            mode = m
            useFront = m == ScouterMode.POWER_UP
            app.haptics.click()
            Synth.beep(if (m == ScouterMode.SCAN) 1300.0 else 900.0, 60, 0.3)
        }
    }

    CompositionLocalProvider(LocalHud provides hud) {
        BoxWithConstraints(Modifier.fillMaxSize().onSizeChanged { sim.w = it.width.toFloat(); sim.h = it.height.toFloat() }) {
            val landscape = maxWidth > maxHeight

            // Layer 1: camera and world effects. Shakes as a whole.
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        sim.tick.longValue
                        translationX = sim.shakeX
                        translationY = sim.shakeY
                    }
                    .pointerInput(mode) {
                        detectTapGestures(onTap = { p -> if (mode == ScouterMode.SCAN) { sim.requestManual(p); app.haptics.tick() } })
                    }
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                if (mode == ScouterMode.POWER_UP) {
                    val blurPx = with(LocalDensity.current) { 14.dp.toPx() }
                    Spacer(
                        Modifier.fillMaxSize()
                            .graphicsLayer { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) renderEffect = BlurEffect(blurPx, blurPx, TileMode.Decal) }
                            .drawBehind { sim.tick.longValue; drawPowerUpGlow(sim) }
                    )
                }
                Spacer(
                    Modifier.fillMaxSize().drawBehind {
                        sim.tick.longValue
                        if (mode == ScouterMode.SCAN) {
                            // Outside the lens the world is a touch darker, like looking past the glass.
                            drawRect(Color.Black.copy(alpha = 0.12f))
                            drawReticleLayer(sim, redLens)
                        } else drawPowerUpLayer(sim)
                        drawFlashAndShock(sim)
                    }
                )
            }

            // Layer 2: the scouter itself, a physical object tilted in 3D and swaying with the phone.
            LensAssembly(sim, tilt, landscape, redLens, latin, mode)

            // Camera problem message.
            val err = cameraError
            if (err != null && !capturing) {
                Text(
                    err,
                    Modifier.align(Alignment.Center).padding(horizontal = 40.dp)
                        .clip(RoundedCornerShape(12.dp)).background(NavyPanel.copy(alpha = 0.92f))
                        .border(1.dp, GiOrange, RoundedCornerShape(12.dp)).padding(14.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = Cream
                )
            }

            // Hints near the bottom centre.
            if (!capturing) {
                Column(
                    Modifier.align(if (landscape) Alignment.BottomStart else Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = if (landscape) 96.dp else 0.dp, bottom = if (landscape) 10.dp else 112.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (mode == ScouterMode.SCAN && sim.showManualHint) HintText("No face found · tap to lock manually")
                    if (mode == ScouterMode.POWER_UP) PowerUpHint(sim, showHint || !micGranted, micGranted)
                    else if (showHint && sim.locked) HintText("Hold the number to charge")
                }
            }

            // Controls.
            if (!capturing) {
                Controls(
                    landscape = landscape, mode = mode, micGranted = micGranted,
                    onBack = { Nav.pop() }, onMode = switchMode, onAskMic = onAskMic,
                    onFlip = { useFront = !useFront; sim.resetLock(); app.haptics.click() },
                    onShutter = { capturing = true; Synth.beep(1800.0, 40, 0.2) }
                )
            }

            val bannerText = banner.value
            if (bannerText != null && !capturing) {
                Text(
                    bannerText,
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp, start = 32.dp, end = 32.dp)
                        .clip(RoundedCornerShape(12.dp)).background(NavyPanel.copy(alpha = 0.92f))
                        .border(1.5.dp, GiOrange, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                    color = SaiyanGold, fontFamily = Bangers, fontSize = 18.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center
                )
            }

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
    if (mode == ScouterMode.SCAN && !useFront && !gs.settings.firstScanNoticeShown) {
        val accept = { Game.updateSettings { it.copy(firstScanNoticeShown = true) } }
        AlertDialog(
            onDismissRequest = { accept() },
            confirmButton = { TextButton(onClick = { accept() }) { Text("Got it") } },
            title = { Text("Before you scan someone") },
            text = { Text("Scans stay on this phone. No face images are stored or uploaded. Only scan people who are okay with it.") }
        )
    }
}

// ---------------------------------------------------------------- Lens assembly

/** Places a child exactly over the sim's (animated) lens rectangle. Reads it in the layout phase only. */
private fun Modifier.overLens(sim: ScouterSim): Modifier = layout { measurable, constraints ->
    sim.tick.longValue
    val r = sim.lens
    val w = r.width.roundToInt().coerceAtLeast(1)
    val h = r.height.roundToInt().coerceAtLeast(1)
    val p = measurable.measure(Constraints.fixed(w, h))
    layout(constraints.maxWidth, constraints.maxHeight) { p.place(r.left.roundToInt(), r.top.roundToInt()) }
}

@Composable
private fun LensAssembly(sim: ScouterSim, tilt: State<Tilt>, landscape: Boolean, red: Boolean, latin: Boolean, mode: ScouterMode) {
    val camDist = LocalDensity.current.density * 14f
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            sim.tick.longValue
            val tl = tilt.value
            val lens = sim.lens
            // The glass sits in front of one eye, angled away from the housing, like a real scouter.
            val baseY = if (landscape) 14f else 0f
            val baseX = if (landscape) 0f else 10f
            rotationY = baseY + tl.x * 9f
            rotationX = baseX - tl.y * 7f
            cameraDistance = camDist
            if (size.width > 0f && size.height > 0f && lens.width > 0f) {
                // Hinge at the housing so the far edge of the lens swings toward the viewer.
                val hx = if (landscape) lens.left else lens.center.x
                val hy = if (landscape) lens.center.y else lens.top
                transformOrigin = TransformOrigin(hx / size.width, hy / size.height)
            }
            translationX = tl.x * 6.dp.toPx()
            translationY = tl.y * 6.dp.toPx()
        }
    ) {
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                sim.tick.longValue
                val tl = tilt.value
                drawScouterDevice(sim, Offset(tl.x, tl.y), red)
            }
        )
        // HUD text printed on the glass.
        Box(Modifier.overLens(sim).padding(horizontal = 18.dp, vertical = 12.dp)) {
            if (mode == ScouterMode.SCAN) ScanHud(sim, latin) else PowerUpHud(sim, latin)
        }
    }
}

@Composable
private fun ScanHud(sim: ScouterSim, latin: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val small = maxHeight < 180.dp
        val boxW = maxWidth
        Column(Modifier.align(Alignment.TopStart)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScriptLine("SCOUTER")
                Spacer(Modifier.width(6.dp))
                HudLine("DBZ-1 · SCAN")
            }
            LockLine(sim)
        }
        if (!small) Readouts(sim, Modifier.align(Alignment.TopEnd))
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            if (sim.manualLocked) HudLine("MANUAL LOCK", lockColor())
            if (sim.locked) HudLine("POWER LEVEL")
            PowerDisplay(sim, latin, showNumber = sim.locked, maxWidth = boxW - 16.dp, digitHeight = if (small) 34.dp else 54.dp)
            if (sim.locked) StatusLine(sim, big = !small)
        }
    }
}

@Composable
private fun PowerUpHud(sim: ScouterSim, latin: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boxW = maxWidth
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScriptLine("KI")
                Spacer(Modifier.width(6.dp))
                FormLine(sim)
            }
            Spacer(Modifier.height(4.dp))
            KiBar(sim, Modifier.fillMaxWidth().height(8.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            PowerDisplay(sim, latin, showNumber = true, maxWidth = boxW - 16.dp, digitHeight = 22.dp)
            StatusLine(sim, big = false)
        }
    }
}

@Composable
private fun FormLine(sim: ScouterSim) {
    val tierId = sim.tierUi
    val tier = Game.config.tiers.firstOrNull { it.id == tierId } ?: Game.config.tiers.first()
    Text(
        tier.name.uppercase(),
        color = tierTint(tier.id), fontFamily = Bangers, fontSize = 18.sp, letterSpacing = 1.5.sp, maxLines = 1,
        style = TextStyle(shadow = Shadow(Navy.copy(alpha = 0.8f), Offset(2f, 2f), 4f))
    )
}

/** KI charge with tick marks at each form threshold. Forms still locked behind a wish are hatched. */
@Composable
private fun KiBar(sim: ScouterSim, modifier: Modifier) {
    val hud = LocalHud.current
    Canvas(modifier) {
        sim.tick.longValue
        val r = sim.reading
        val range = Game.config.power.dynamicRange
        val base = r.base.coerceAtLeast(1.0)
        fun xFor(power: Double) = (kotlin.math.log10(power / base) / range).toFloat().coerceIn(0f, 1f) * size.width
        drawRect(Color.Black.copy(alpha = 0.45f), size = size)
        val fill = r.ki.toFloat().coerceIn(0f, 1f) * size.width
        val col = auraColorFor(sim.shownTier).let { if (sim.shownTier == 0) hud else it }
        drawRect(Brush.horizontalGradient(listOf(col.copy(alpha = 0.6f), col)), size = Size(fill, size.height))
        if (r.charging) drawRect(Color.White.copy(alpha = 0.25f + 0.25f * sin(sim.t * 20f)), Offset(fill - 3f, 0f), Size(3f, size.height))
        val maxTier = Game.maxTier()
        for (tier in Game.config.tiers) {
            if (tier.id == 0) continue
            val x = xFor(tier.threshold)
            drawLine(if (tier.id > maxTier) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.8f), Offset(x, 0f), Offset(x, size.height), 2f)
        }
        drawRect(hud.copy(alpha = 0.7f), size = size, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
    }
}

@Composable
private fun PowerUpHint(sim: ScouterSim, show: Boolean, micGranted: Boolean) {
    sim.slowTick.intValue
    val text = when {
        !micGranted -> "Mic off · hold the number to charge"
        sim.reading.charging -> null
        sim.audio.active -> "Keep going…"
        show -> "SCREAM to power up · hold it for the next form"
        else -> null
    }
    if (text != null) HintText(text)
}

// ---------------------------------------------------------------- Controls

@Composable
private fun Controls(
    landscape: Boolean, mode: ScouterMode, micGranted: Boolean,
    onBack: () -> Unit, onMode: (ScouterMode) -> Unit, onAskMic: () -> Unit, onFlip: () -> Unit, onShutter: () -> Unit
) {
    if (landscape) {
        // Right-hand column: thumb reach while holding the phone sideways.
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(10.dp)) {
            Column(Modifier.align(Alignment.TopEnd).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!micGranted) { HudButton("MIC", "Enable microphone", onAskMic); Spacer(Modifier.width(8.dp)) }
                    HudButton("‹", "Back", onBack)
                }
                ModeSwitch(mode, vertical = true, onMode)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HudButton("⇄", "Flip camera", onFlip)
                    Spacer(Modifier.width(10.dp))
                    Shutter(onShutter)
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HudButton("‹", "Back", onBack)
                Spacer(Modifier.weight(1f))
                if (!micGranted) { HudButton("MIC OFF", "Enable microphone", onAskMic); Spacer(Modifier.width(8.dp)) }
                HudButton("⇄", "Flip camera", onFlip)
            }
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Shutter(onShutter)
                Spacer(Modifier.height(12.dp))
                ModeSwitch(mode, vertical = false, onMode)
            }
        }
    }
}

@Composable
private fun ModeSwitch(mode: ScouterMode, vertical: Boolean, onMode: (ScouterMode) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val content: @Composable () -> Unit = {
        for (m in ScouterMode.entries) {
            val on = m == mode
            Text(
                if (m == ScouterMode.SCAN) "SCAN" else "POWER UP",
                Modifier.clip(shape).background(if (on) GiOrange else Color.Transparent)
                    .clickable { onMode(m) }
                    .semantics { contentDescription = if (m == ScouterMode.SCAN) "Scan mode" else "Power up mode" }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                color = if (on) Navy else Cream, fontFamily = Bangers, fontSize = 17.sp, letterSpacing = 1.sp, maxLines = 1
            )
        }
    }
    val mod = Modifier.clip(shape).background(NavyPanel.copy(alpha = 0.85f)).border(1.5.dp, GiOrange, shape).padding(3.dp)
    if (vertical) Column(mod, horizontalAlignment = Alignment.CenterHorizontally) { content() } else Row(mod) { content() }
}

@Composable
private fun Shutter(onClick: () -> Unit) {
    Box(
        Modifier.size(58.dp).clip(CircleShape).background(Cream.copy(alpha = 0.25f)).border(3.dp, Cream, CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = "Save snapshot" },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color.White, Cream))))
    }
}

@Composable
private fun HudButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(NavyPanel.copy(alpha = 0.85f))
            .border(1.5.dp, GiOrange, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Cream, fontFamily = Bangers, fontSize = if (label.length <= 2) 24.sp else 16.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------- HUD text

private val HudStyleSize = 11.sp

@Composable
private fun lockColor(): Color = if (LocalHud.current == RedHud) SaiyanGold else ReticleRed

@Composable
private fun HudLine(text: String, color: Color = LocalHud.current, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start, fontSize: TextUnit = HudStyleSize) {
    Text(
        text, modifier, color = color, fontFamily = Orbitron, fontSize = fontSize, letterSpacing = 1.sp, textAlign = align, maxLines = 1,
        style = TextStyle(shadow = Shadow(color.copy(alpha = 0.6f), Offset.Zero, 6f))
    )
}

/** Scouter script. The DBSScouter font only has 0-9 and A-Z. */
@Composable
private fun ScriptLine(text: String, color: Color = LocalHud.current) {
    Text(text, color = color.copy(alpha = 0.9f), fontFamily = ScouterScript, fontSize = 13.sp, maxLines = 1)
}

@Composable
private fun HintText(text: String) {
    Text(
        text,
        Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(Navy.copy(alpha = 0.65f)).padding(horizontal = 10.dp, vertical = 4.dp),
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
        HudLine(value, modifier = Modifier.width(58.dp), align = TextAlign.End)
    }
}

@Composable
private fun Readouts(sim: ScouterSim, modifier: Modifier) {
    sim.slowTick.intValue
    val r = sim.reading
    val a = sim.audio
    val secs = sim.t.toInt()
    fun pct(v: Double) = "${(v * 100).roundToInt().coerceIn(0, 100)}%"
    Column(modifier, horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("●", color = if (secs % 2 == 0) ReticleRed else Color.Transparent, fontSize = HudStyleSize)
            Spacer(Modifier.width(4.dp))
            HudLine(String.format(Locale.US, "REC %02d:%02d", secs / 60, secs % 60))
        }
        ReadoutRow("BASE", if (sim.locked) formatPower(r.base) else "--")
        ReadoutRow("KI", pct(r.ki))
        ReadoutRow("SCREAM", if (a.active) pct(a.strength) else "--")
        ReadoutRow("ROOM", String.format(Locale.US, "%.0f dB", a.floorDb))
        ReadoutRow("FPS", sim.fps.roundToInt().toString())
    }
}

@Composable
private fun PowerDisplay(sim: ScouterSim, latin: Boolean, showNumber: Boolean, maxWidth: Dp, digitHeight: Dp) {
    sim.tick.longValue
    val color = LocalHud.current
    Box(
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    sim.hold = true
                    try { tryAwaitRelease() } finally { sim.hold = false }
                })
            }
            .semantics { contentDescription = "Power level reading. Press and hold to charge." }
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
            val perHeight = 0.8f * n + 0.1f
            val h = minOf(digitHeight, maxWidth / perHeight)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphNumber(v, h, color, Modifier.wrapContentWidth(unbounded = true), glitch = glitch, latin = latin)
                if (!latin) Text(formatPower(value), color = color.copy(alpha = 0.85f), fontFamily = Orbitron, fontSize = 11.sp, letterSpacing = 1.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun StatusLine(sim: ScouterSim, big: Boolean) {
    sim.slowTick.intValue
    val word = Game.config.statusFor(sim.displayed)
    if (word.contains("9000")) {
        val flash = if ((sim.t * 6f).toInt() % 2 == 0) StarRed else SaiyanGold
        Text(
            word.uppercase(),
            Modifier.graphicsLayer {
                sim.tick.longValue
                val dt = sim.t - sim.over9000T
                val pop = if (dt in 0f..0.6f) 0.6f * (1f - dt / 0.6f) else 0f
                val s = 1f + pop + 0.06f * sin(sim.t * 12f)
                scaleX = s; scaleY = s
            },
            color = flash, fontFamily = Bangers, fontSize = if (big) 32.sp else 22.sp, letterSpacing = 2.sp, maxLines = 1,
            style = TextStyle(shadow = Shadow(Navy, Offset(3f, 3f), 6f))
        )
    } else {
        Text(
            word.uppercase(),
            color = LocalHud.current, fontFamily = Bangers, fontSize = if (big) 22.sp else 16.sp, letterSpacing = 2.sp, maxLines = 1,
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
