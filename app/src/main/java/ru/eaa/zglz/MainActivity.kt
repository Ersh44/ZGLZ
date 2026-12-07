package ru.eaa.zglz

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.media.ExifInterface
import android.net.Uri
import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.DrawableRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

// Один лёгкий тик примерно на 1% хода зума; на упорах — отклик вдвое сильнее.
private const val ZoomHapticStep = 0.01f

private data class FrozenFrame(val bitmap: Bitmap, val orientation: Int)
private data class RegionOverlay(val image: ImageBitmap, val rect: Rect)
private val RegionOrientations = setOf(EXIF_NORMAL, EXIF_ROTATE_90, EXIF_ROTATE_180, EXIF_ROTATE_270)

class MainActivity : ComponentActivity() {
    internal var volumeShutter: (() -> Unit)? = null

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val shutter = volumeShutter
            if (shutter != null) {
                shutter()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                    LoupeScreen()
                }
            }
        }
    }
}

@Composable
fun LoupeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    val ioExecutor = remember { Executors.newSingleThreadExecutor() }
    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
    // Прогресс зума, на котором последний раз давали отклик; -1 — ещё не было.
    val hapticProgress = remember { floatArrayOf(-1f) }
    val updatePrefs = remember { context.getSharedPreferences("zglz_update", Context.MODE_PRIVATE) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableStateOf(0) }
    val focusAlpha = remember { Animatable(0f) }

    LaunchedEffect(focusTick) {
        if (focusTick > 0) {
            focusAlpha.snapTo(1f)
            focusAlpha.animateTo(0f, tween(900))
        }
    }

    DisposableEffect(ioExecutor) {
        onDispose { ioExecutor.shutdown() }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var toastText by remember { mutableStateOf<String?>(null) }
    fun toast(message: String) { toastText = message }
    LaunchedEffect(toastText) {
        toastText?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            toastText = null
        }
    }

    val storageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) toast("Разрешение выдано — нажмите «Сохранить» ещё раз") }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ provider = runCatching { future.get() }.getOrNull() }, mainExecutor)
    }

    var cameras by remember { mutableStateOf<List<CameraInfo>>(emptyList()) }
    var cameraIndex by remember { mutableStateOf(0) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var minZoom by remember { mutableStateOf(1f) }
    var maxZoom by remember { mutableStateOf(10f) }
    var zoom by remember { mutableStateOf(1f) }
    var torch by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }

    var frozen by remember { mutableStateOf<Bitmap?>(null) }
    var frozenFile by remember { mutableStateOf<File?>(null) }
    var rotationDegrees by remember { mutableStateOf(0f) }
    var frozenScale by remember { mutableStateOf(1f) }
    var frozenOrientation by remember { mutableStateOf(ExifInterface.ORIENTATION_NORMAL) }
    var frozenResetSignal by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        onDispose { frozenFile?.delete() }
    }
    var inverted by remember { mutableStateOf(false) }
    var contrast by remember { mutableStateOf(1f) }
    var report by remember { mutableStateOf("") }
    var showReport by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var updateUrl by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }

    LaunchedEffect(provider) {
        val p = provider ?: return@LaunchedEffect
        cameras = p.availableCameraInfos.filter { info ->
            Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        }
        cameraIndex = 0
    }

    LaunchedEffect(provider, previewView, cameraIndex, hasCameraPermission) {
        val p = provider ?: return@LaunchedEffect
        val pv = previewView ?: return@LaunchedEffect
        val selector = cameras.getOrNull(cameraIndex)?.let { selectorFor(it) }
            ?: CameraSelector.DEFAULT_BACK_CAMERA
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
        runCatching {
            p.unbindAll()
            val bound = p.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            camera = bound
            imageCapture = capture
            hasFlash = bound.cameraInfo.hasFlashUnit()
            val state = bound.cameraInfo.zoomState.value
            minZoom = state?.minZoomRatio ?: 1f
            maxZoom = (state?.maxZoomRatio ?: 10f).coerceAtMost(20f)
            zoom = 1f
            torch = false
        }.onFailure { toast("Камера недоступна: ${it.message}") }
    }

    DisposableEffect(camera) {
        val c = camera
        hapticProgress[0] = -1f
        val observer = Observer<ZoomState> { state ->
            zoom = state.zoomRatio
            val lo = state.minZoomRatio
            val hi = state.maxZoomRatio.coerceAtMost(20f)
            minZoom = lo
            maxZoom = hi
            if (hi > lo && state.zoomRatio > 0f) {
                val progress = (ln(state.zoomRatio / lo) / ln(hi / lo)).coerceIn(0f, 1f)
                val previous = hapticProgress[0]
                if (previous >= 0f && abs(progress - previous) > 0.0005f) {
                    val atLimit = progress <= 0.001f || progress >= 0.999f
                    val wasAtLimit = previous <= 0.001f || previous >= 0.999f
                    when {
                        // Дошли до min или max — амплитуда вдвое сильнее обычного тика.
                        atLimit && !wasAtLimit -> vibrateOnce(vibrator, 16, 80)
                        !atLimit && abs(progress - previous) >= ZoomHapticStep ->
                            vibrateOnce(vibrator, 8, 40)
                    }
                }
                hapticProgress[0] = progress
            } else {
                hapticProgress[0] = -1f
            }
        }
        c?.cameraInfo?.zoomState?.observe(lifecycleOwner, observer)
        onDispose { c?.cameraInfo?.zoomState?.removeObserver(observer) }
    }

    LaunchedEffect(provider, cameras) {
        val p = provider ?: return@LaunchedEffect
        report = buildCameraReport(p.availableCameraInfos)
    }

    fun setZoom(requested: Float) {
        val c = camera ?: return
        val target = requested.coerceIn(minZoom, maxZoom)
        if (target != zoom) c.cameraControl.setZoomRatio(target)
    }

    fun focusAt(offset: Offset) {
        val c = camera ?: return
        val pv = previewView ?: return
        runCatching {
            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
            c.cameraControl.startFocusAndMetering(action)
        }
    }

    fun freezeFrame() {
        val capture = imageCapture ?: return
        frozenFile?.delete()
        val file = File(context.cacheDir, "zglz_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(options, ioExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val frame = decodeSampled(file)
                mainExecutor.execute {
                    if (frame != null) {
                        frozen = frame.bitmap
                        frozenOrientation = frame.orientation
                        frozenFile = file
                        rotationDegrees = 0f
                        frozenScale = 1f
                    } else {
                        toast("Не удалось прочитать кадр")
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainExecutor.execute { toast("Ошибка съёмки: ${exception.message}") }
            }
        })
    }

    fun discardFrozen() {
        frozen = null
        frozenFile?.delete()
        frozenFile = null
        rotationDegrees = 0f
        frozenScale = 1f
    }

    fun saveFrozen() {
        val file = frozenFile ?: return
        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "ZGlz_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ZGlz")
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            toast("Не удалось сохранить")
            return
        }
        runCatching {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        }.onSuccess { toast("Сохранено в галерею") }
            .onFailure { toast("Ошибка сохранения: ${it.message}") }
    }

    fun openUrl(url: String) {
        if (!url.startsWith("https://")) {
            toast("Ссылка отклонена")
            return
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure { toast("Не удалось открыть ссылку") }
    }

    fun shareFrozen() {
        val file = frozenFile ?: return
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
        if (uri == null) {
            toast("Не удалось поделиться")
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "ZGlz", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(send, "Поделиться кадром"))
        }.onFailure { toast("Не удалось поделиться") }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (checkingUpdate) {
            if (!silent) toast("Проверка уже идёт")
            return
        }
        checkingUpdate = true
        if (!silent) toast("Проверяю обновления…")
        ioExecutor.execute {
            val result = runCatching { fetchLatestRelease() }
            mainExecutor.execute {
                checkingUpdate = false
                result.onSuccess { (tag, url) ->
                    val latest = tag.removePrefix("v").trim()
                    updatePrefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
                    updateUrl = url
                    if (isNewer(latest, versionName)) {
                        if (silent) {
                            toast("Доступна версия $latest")
                        } else {
                            updateMessage = "Доступна версия $latest. У вас $versionName."
                        }
                    } else if (!silent) {
                        updateMessage = "У вас последняя версия: $versionName."
                    }
                }.onFailure { error ->
                    updateUrl = null
                    if (!silent) {
                        updateMessage =
                            "Не удалось проверить обновления: ${error.message ?: "нет связи"}"
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val last = updatePrefs.getLong("last_check", 0L)
        if (System.currentTimeMillis() - last > 24 * 60 * 60 * 1000L) {
            checkForUpdates(silent = true)
        }
    }

    DisposableEffect(Unit) {
        val activity = context as? MainActivity
        activity?.volumeShutter = {
            if (frozen == null && !showSettings) freezeFrame()
        }
        onDispose { activity?.volumeShutter = null }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (!hasCameraPermission) {
            PermissionPanel { permissionLauncher.launch(Manifest.permission.CAMERA) }
        } else if (frozen == null) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewView = this
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            focusAt(offset)
                            focusPoint = offset
                            focusTick++
                        }
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, gestureZoom, _ ->
                            setZoom(zoom * gestureZoom)
                        }
                    },
                update = { pv ->
                    if (Build.VERSION.SDK_INT >= 31) {
                        pv.setRenderEffect(
                            if (inverted || contrast != 1f) {
                                RenderEffect.createColorFilterEffect(
                                    ColorMatrixColorFilter(colorMatrixValues(inverted, contrast))
                                )
                            } else {
                                null
                            }
                        )
                    }
                }
            )
        } else {
            FrozenImage(
                bitmap = frozen!!,
                sourceFile = frozenFile,
                orientation = frozenOrientation,
                inverted = inverted,
                contrast = contrast,
                rotationDegrees = rotationDegrees,
                onRotationChange = { rotationDegrees = it },
                onScaleChange = { frozenScale = it },
                resetSignal = frozenResetSignal,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (frozen == null) {
            val point = focusPoint
            if (point != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val alpha = focusAlpha.value
                    if (alpha > 0f) {
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = 26.dp.toPx(),
                            center = point,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = Color(0xFF4DD0E1).copy(alpha = alpha),
                            radius = 34.dp.toPx(),
                            center = point,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val scaleTop = maxHeight * 0.45f
            Text(
                text = if (frozen == null) {
                    String.format(Locale.US, "%.1f×", zoom) +
                        if (cameras.size > 1) "  ·  ${cameraIndex + 1}/${cameras.size}" else ""
                } else {
                    val angle = Math.round(normalizeDegrees(rotationDegrees))
                    if (angle % 90 == 0) "кадр" else "кадр · $angle°"
                },
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .pointerInput(frozen) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (frozen == null) {
                                    setZoom(1f)
                                } else {
                                    frozenScale = 1f
                                    frozenResetSignal++
                                }
                            }
                        )
                    },
                color = Color(0xFFB0BEC5),
                fontSize = 14.sp
            )
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                SettingsButton(
                    modifier = Modifier,
                    onClick = { showSettings = !showSettings }
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxSize().padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Measure the buttons first; the upper panel gets only the remaining height.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val scaleHeight = maxHeight - scaleTop
                    if (frozen == null && camera != null && maxZoom > minZoom && maxHeight >= 48.dp) {
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(scaleHeight.coerceAtLeast(48.dp))) {
                            ZoomScale(
                                label = "Зум слева",
                                zoom = zoom,
                                range = minZoom..maxZoom,
                                onZoomChange = ::setZoom,
                                modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight()
                            )
                            ZoomScale(
                                label = "Зум справа",
                                zoom = zoom,
                                range = minZoom..maxZoom,
                                onZoomChange = ::setZoom,
                                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                            )
                        }
                    }
                }
                if (frozen == null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(19.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasFlash) {
                            ControlButton(
                                icon = if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                label = "свет",
                                active = torch
                            ) {
                                camera?.cameraControl?.enableTorch(!torch)
                                torch = !torch
                            }
                        }
                        if (cameras.size > 1) {
                            ControlButton(icon = Icons.Filled.Cameraswitch, label = "камера") {
                                cameraIndex = (cameraIndex + 1) % cameras.size
                            }
                        }
                        ControlButton(
                            icon = Icons.Filled.InvertColors,
                            label = "инверсия",
                            active = inverted
                        ) { inverted = !inverted }
                        ControlButton(icon = Icons.Filled.Exposure, label = "контраст") {
                            contrast = when (contrast) {
                                1f -> 1.5f
                                1.5f -> 2f
                                else -> 1f
                            }
                        }
                    }
                    Spacer(Modifier.size(16.dp))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FilledIconButton(
                                onClick = { freezeFrame() },
                                modifier = Modifier.size(76.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color(0xFF4DD0E1)
                                )
                            ) {
                                Icon(
                                    Icons.Filled.PhotoCamera,
                                    contentDescription = "Заморозить кадр",
                                    tint = Color.Black,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(Modifier.size(8.dp))
                            Text("заморозить", color = Color(0xFFB0BEC5), fontSize = 11.sp)
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlButton(icon = Icons.AutoMirrored.Filled.RotateLeft, label = "влево") {
                            rotationDegrees = normalizeDegrees(rotationDegrees - 90f)
                        }
                        ControlButton(icon = Icons.AutoMirrored.Filled.RotateRight, label = "вправо") {
                            rotationDegrees = normalizeDegrees(rotationDegrees + 90f)
                        }
                        ControlButton(icon = Icons.Filled.Share, label = "поделиться") {
                            shareFrozen()
                        }
                    }
                    Spacer(Modifier.size(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlButton(icon = Icons.AutoMirrored.Filled.ArrowBack, label = "к камере") {
                            discardFrozen()
                        }
                        ControlButton(
                            icon = Icons.Filled.InvertColors,
                            label = "инверсия",
                            active = inverted
                        ) { inverted = !inverted }
                        ControlButton(icon = Icons.Filled.Exposure, label = "контраст") {
                            contrast = when (contrast) {
                                1f -> 1.5f
                                1.5f -> 2f
                                else -> 1f
                            }
                        }
                        ControlButton(icon = Icons.Filled.Save, label = "сохранить") { saveFrozen() }
                    }
                    Spacer(Modifier.size(10.dp))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterStart),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GestureHintIcon(R.drawable.gesture_zoom, "масштаб")
                            GestureHintIcon(R.drawable.gesture_rotate, "поворот")
                            GestureHintIcon(
                                R.drawable.gesture_pan,
                                "сдвинуть",
                                tint = if (frozenScale > 1.001f) {
                                    Color.White
                                } else {
                                    Color(0xFF37474F)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Настройки") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showSettings = false
                            showReport = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Паспорт камеры") }
                    TextButton(
                        onClick = {
                            showSettings = false
                            checkForUpdates()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Проверить обновление") }
                    TextButton(
                        onClick = {
                            showSettings = false
                            showAbout = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("О программе") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("Закрыть") }
            }
        )
    }

    if (showReport) {
        AlertDialog(
            onDismissRequest = { showReport = false },
            confirmButton = {
                TextButton(onClick = { showReport = false }) { Text("Закрыть") }
            },
            title = { Text("Паспорт камеры") },
            text = {
                Box(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(report, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("О программе") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ZGlz — карманная лупа для мелкого текста, этикеток и деталей.")
                    Text("Версия $versionName", fontSize = 14.sp)
                    Text("Связь: ersh44@gmail.com", fontSize = 14.sp)
                    Text("github.com/Ersh44/ZGLZ", color = Color(0xFF4DD0E1), fontSize = 14.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text("Закрыть") }
            },
            dismissButton = {
                TextButton(onClick = { openUrl("https://github.com/Ersh44/ZGLZ") }) {
                    Text("GitHub")
                }
            }
        )
    }

    updateMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { updateMessage = null },
            title = { Text("Проверка обновлений") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { updateMessage = null }) { Text("Закрыть") }
            },
            dismissButton = {
                val url = updateUrl
                if (url != null) {
                    TextButton(onClick = { openUrl(url) }) { Text("Открыть релиз") }
                }
            }
        )
    }
}

@Composable
private fun FrozenImage(
    bitmap: Bitmap,
    sourceFile: File?,
    orientation: Int,
    inverted: Boolean,
    contrast: Float,
    rotationDegrees: Float,
    onRotationChange: (Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    resetSignal: Int,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var overlay by remember { mutableStateOf<RegionOverlay?>(null) }
    val currentRotation by rememberUpdatedState(rotationDegrees)
    val currentOnRotationChange by rememberUpdatedState(onRotationChange)
    val currentOnScaleChange by rememberUpdatedState(onScaleChange)
    val baseImage = remember(bitmap) { bitmap.asImageBitmap() }

    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            scale = 1f
            offset = Offset.Zero
            currentOnScaleChange(1f)
        }
    }
    val colorFilter = remember(inverted, contrast) {
        if (inverted || contrast != 1f) {
            ColorFilter.colorMatrix(ComposeColorMatrix(colorMatrixValues(inverted, contrast)))
        } else {
            null
        }
    }
    BoxWithConstraints(modifier) {
        val normalized = normalizeDegrees(rotationDegrees)
        // Для поворотов около 90°/270° кадр меряется с переставленными сторонами,
        // иначе он обрезался бы по ширине экрана.
        val turned = (normalized >= 45f && normalized < 135f) ||
            (normalized >= 225f && normalized < 315f)
        val frameWidth = if (turned) maxHeight else maxWidth
        val frameHeight = if (turned) maxWidth else maxHeight

        val imageWidth = bitmap.width
        val imageHeight = bitmap.height
        val density = LocalDensity.current
        val frameWidthPx = with(density) { frameWidth.toPx() }
        val frameHeightPx = with(density) { frameHeight.toPx() }
        val screenWidthPx = constraints.maxWidth.toFloat()
        val screenHeightPx = constraints.maxHeight.toFloat()

        LaunchedEffect(
            scale,
            offset,
            rotationDegrees,
            frameWidthPx,
            frameHeightPx,
            imageWidth,
            imageHeight,
            sourceFile,
            orientation
        ) {
            if (scale < 2f || sourceFile == null || orientation !in RegionOrientations) {
                if (scale < 1.5f) overlay = null
                return@LaunchedEffect
            }
            delay(140)
            val rect = visibleImageRect(
                screenWidth = screenWidthPx,
                screenHeight = screenHeightPx,
                frameWidth = frameWidthPx,
                frameHeight = frameHeightPx,
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                scale = scale,
                offset = offset,
                rotationDegrees = rotationDegrees
            )
            if (rect.width < 2f || rect.height < 2f) return@LaunchedEffect
            if (rect.width * rect.height > imageWidth * imageHeight * 0.55f) {
                overlay = null
                return@LaunchedEffect
            }
            val decoded = withContext(Dispatchers.IO) {
                decodeRegion(sourceFile, orientation, rect, imageWidth, imageHeight)
            }
            if (decoded != null) {
                overlay = RegionOverlay(decoded.asImageBitmap(), rect)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = frameWidth, height = frameHeight)
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    val viewSize = size
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        val startScale = scale
                        val startOffset = offset
                        val startRotation = currentRotation
                        var zoomAccum = 1f
                        var panAccum = Offset.Zero
                        var rotationAccum = 0f
                        var pastSlop = false
                        var lastRotation = startRotation
                        do {
                            val event = awaitPointerEvent()
                            zoomAccum *= event.calculateZoom()
                            panAccum += event.calculatePan()
                            rotationAccum += event.calculateRotation()
                            if (!pastSlop) {
                                val zoomMotion =
                                    abs(1f - zoomAccum) * max(viewSize.width, viewSize.height)
                                if (panAccum.getDistance() > touchSlop ||
                                    zoomMotion > touchSlop ||
                                    abs(rotationAccum) > 1.5f
                                ) {
                                    pastSlop = true
                                }
                            }
                            if (pastSlop) {
                                val newScale = (startScale * zoomAccum).coerceIn(1f, 8f)
                                scale = newScale
                                currentOnScaleChange(newScale)
                                // Без увеличения кадр не двигаем: иначе он уезжает в пустоту.
                                offset = if (newScale <= 1.001f) {
                                    Offset.Zero
                                } else {
                                    startOffset + panAccum
                                }
                                // calculateRotation() уже в градусах — не переводим повторно.
                                lastRotation = normalizeDegrees(startRotation + rotationAccum)
                                currentOnRotationChange(lastRotation)
                                event.changes.forEach {
                                    if (it.positionChanged()) it.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (pastSlop) {
                            val snapped = snapToRightAngle(lastRotation)
                            if (snapped != lastRotation) currentOnRotationChange(snapped)
                        }
                    }
                }
                .rotate(rotationDegrees)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val fit = min(size.width / imageWidth, size.height / imageHeight)
                val drawWidth = imageWidth * fit
                val drawHeight = imageHeight * fit
                val left = (size.width - drawWidth) / 2f
                val top = (size.height - drawHeight) / 2f
                drawImage(
                    image = baseImage,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(
                        drawWidth.roundToInt().coerceAtLeast(1),
                        drawHeight.roundToInt().coerceAtLeast(1)
                    ),
                    colorFilter = colorFilter
                )
                overlay?.let { region ->
                    drawImage(
                        image = region.image,
                        dstOffset = IntOffset(
                            (left + region.rect.left * fit).roundToInt(),
                            (top + region.rect.top * fit).roundToInt()
                        ),
                        dstSize = IntSize(
                            (region.rect.width * fit).roundToInt().coerceAtLeast(1),
                            (region.rect.height * fit).roundToInt().coerceAtLeast(1)
                        ),
                        colorFilter = colorFilter
                    )
                }
            }
        }
    }
}

private fun vibrateOnce(vibrator: Vibrator?, durationMs: Long, amplitude: Int) {
    val device = vibrator ?: return
    if (!device.hasVibrator()) return
    val effect = if (device.hasAmplitudeControl()) {
        VibrationEffect.createOneShot(durationMs, amplitude)
    } else {
        // Без управления амплитудой различаем тик и упор длительностью.
        VibrationEffect.createOneShot(
            if (amplitude >= 80) durationMs * 2 else durationMs,
            VibrationEffect.DEFAULT_AMPLITUDE
        )
    }
    runCatching { device.vibrate(effect) }
}

private fun normalizeDegrees(value: Float): Float = ((value % 360f) + 360f) % 360f

private fun snapToRightAngle(value: Float): Float {
    val nearest = Math.round(value / 90f) * 90f
    val delta = ((value - nearest + 540f) % 360f) - 180f
    return if (abs(delta) <= 5f) normalizeDegrees(nearest) else value
}

private fun fetchLatestRelease(): Pair<String, String> {
    val connection = URL("https://api.github.com/repos/Ersh44/ZGLZ/releases")
        .openConnection() as HttpURLConnection
    connection.connectTimeout = 8000
    connection.readTimeout = 8000
    connection.setRequestProperty("User-Agent", "ZGlz")
    connection.setRequestProperty("Accept", "application/vnd.github+json")
    try {
        val code = connection.responseCode
        if (code != 200) error("HTTP $code")
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val releases = JSONArray(body)
        if (releases.length() == 0) error("нет релизов")
        val latest = releases.getJSONObject(0)
        val tag = latest.optString("tag_name")
        val htmlUrl = latest.optString("html_url")
            .takeIf { it.startsWith("https://github.com/Ersh44/ZGLZ/releases/") }
            ?: "https://github.com/Ersh44/ZGLZ/releases"
        if (tag.isBlank()) error("в релизе нет тега")
        return tag to htmlUrl
    } finally {
        connection.disconnect()
    }
}

private fun isNewer(remote: String, current: String): Boolean {
    val remoteParts = remote.split('.').map { it.toIntOrNull() ?: 0 }
    val currentParts = current.split('.').map { it.toIntOrNull() ?: 0 }
    for (index in 0 until maxOf(remoteParts.size, currentParts.size)) {
        val remotePart = remoteParts.getOrElse(index) { 0 }
        val currentPart = currentParts.getOrElse(index) { 0 }
        if (remotePart != currentPart) return remotePart > currentPart
    }
    return false
}

@Composable
private fun SettingsButton(modifier: Modifier, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color(0x66000000),
            contentColor = Color.White
        )
    ) {
        Icon(Icons.Filled.Settings, contentDescription = "Настройки")
    }
}

@Composable
private fun GestureHintIcon(
    @DrawableRes resId: Int,
    description: String,
    tint: Color = Color.White
) {
    Icon(
        painter = painterResource(resId),
        contentDescription = description,
        tint = tint,
        modifier = Modifier.size(52.dp)
    )
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(54.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (active) Color(0xFF4DD0E1) else Color(0x66000000)
            )
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White
            )
        }
        Spacer(Modifier.size(4.dp))
        Text(label, color = Color(0xFFB0BEC5), fontSize = 10.sp)
    }
}

@Composable
private fun PermissionPanel(onRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "ZGlz нужна камера",
            color = Color.White,
            fontSize = 22.sp
        )
        Spacer(Modifier.size(12.dp))
        Text(
            "Без доступа к камере лупа не работает.",
            color = Color(0xFFB0BEC5),
            fontSize = 14.sp
        )
        Spacer(Modifier.size(20.dp))
        FilledIconButton(onClick = onRequest, modifier = Modifier.size(64.dp)) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = "Разрешить")
        }
    }
}

private fun selectorFor(info: CameraInfo): CameraSelector {
    val id = Camera2CameraInfo.from(info).cameraId
    return CameraSelector.Builder()
        .addCameraFilter { infos ->
            infos.filter { Camera2CameraInfo.from(it).cameraId == id }
        }
        .build()
}

private fun decodeSampled(file: File, maxSide: Int = 3200): FrozenFrame? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
    // BitmapFactory не применяет EXIF: без этого портретный кадр показывался боком.
    val orientation = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    return FrozenFrame(applyExifOrientation(decoded, orientation), orientation)
}

@Suppress("DEPRECATION")
private fun decodeRegion(
    file: File,
    orientation: Int,
    displayRect: Rect,
    displayWidth: Int,
    displayHeight: Int
): Bitmap? {
    if (orientation !in RegionOrientations) return null
    val decoder = runCatching {
        BitmapRegionDecoder.newInstance(file.absolutePath, false)
    }.getOrNull() ?: return null
    return try {
        val raw = displayToRawRect(
            display = displayRect,
            orientation = orientation,
            rawWidth = decoder.width,
            rawHeight = decoder.height,
            displayWidth = displayWidth,
            displayHeight = displayHeight
        ) ?: return null
        var sample = 1
        while (maxOf(raw.width, raw.height) / sample > 2048) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val androidRect = android.graphics.Rect(raw.left, raw.top, raw.right, raw.bottom)
        val region = decoder.decodeRegion(androidRect, options) ?: return null
        applyExifOrientation(region, orientation)
    } catch (_: Throwable) {
        null
    } finally {
        decoder.recycle()
    }
}

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap = when (orientation) {
    ExifInterface.ORIENTATION_ROTATE_90 -> bitmap.transformed(90f)
    ExifInterface.ORIENTATION_ROTATE_180 -> bitmap.transformed(180f)
    ExifInterface.ORIENTATION_ROTATE_270 -> bitmap.transformed(270f)
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> bitmap.transformed(0f, flipX = true)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> bitmap.transformed(0f, flipY = true)
    ExifInterface.ORIENTATION_TRANSPOSE -> bitmap.transformed(90f, flipX = true)
    ExifInterface.ORIENTATION_TRANSVERSE -> bitmap.transformed(270f, flipX = true)
    else -> bitmap
}

private fun Bitmap.transformed(
    degrees: Float,
    flipX: Boolean = false,
    flipY: Boolean = false
): Bitmap {
    val matrix = Matrix().apply {
        if (degrees != 0f) postRotate(degrees)
        if (flipX) postScale(-1f, 1f)
        if (flipY) postScale(1f, -1f)
    }
    val result = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    if (result !== this) recycle()
    return result
}

private fun colorMatrixValues(inverted: Boolean, contrast: Float): FloatArray {
    val c = contrast
    return if (inverted) {
        floatArrayOf(
            -c, 0f, 0f, 0f, 127f + 128f * c,
            0f, -c, 0f, 0f, 127f + 128f * c,
            0f, 0f, -c, 0f, 127f + 128f * c,
            0f, 0f, 0f, 1f, 0f
        )
    } else {
        val t = 128f * (1f - c)
        floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    }
}
