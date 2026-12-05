package ru.eaa.zglz

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.media.ExifInterface
import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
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
    var quarterTurns by remember { mutableStateOf(0) }
    var inverted by remember { mutableStateOf(false) }
    var contrast by remember { mutableStateOf(1f) }
    var report by remember { mutableStateOf("") }
    var showReport by remember { mutableStateOf(false) }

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
        val observer = Observer<ZoomState> { state ->
            zoom = state.zoomRatio
            minZoom = state.minZoomRatio
            maxZoom = state.maxZoomRatio.coerceAtMost(20f)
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
        val file = File(context.cacheDir, "zglz_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(options, ioExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val bitmap = decodeSampled(file)
                mainExecutor.execute {
                    if (bitmap != null) {
                        frozen = bitmap
                        frozenFile = file
                        quarterTurns = 0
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
                        detectTapGestures { offset -> focusAt(offset) }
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
                inverted = inverted,
                contrast = contrast,
                rotationQuarterTurns = quarterTurns,
                modifier = Modifier.fillMaxSize()
            )
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val scaleTop = maxHeight * 0.45f
            Text(
                text = if (frozen == null) {
                    String.format(Locale.US, "%.1f×", zoom) +
                        if (cameras.size > 1) "  ·  ${cameraIndex + 1}/${cameras.size}" else ""
                } else {
                    "кадр"
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                color = Color(0xFFB0BEC5),
                fontSize = 14.sp
            )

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
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                        CameraReportButton(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            enabled = report.isNotBlank(),
                            onClick = { showReport = true }
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlButton(icon = Icons.AutoMirrored.Filled.RotateLeft, label = "влево") {
                            quarterTurns = (quarterTurns + 3) % 4
                        }
                        ControlButton(icon = Icons.AutoMirrored.Filled.RotateRight, label = "вправо") {
                            quarterTurns = (quarterTurns + 1) % 4
                        }
                    }
                    Spacer(Modifier.size(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlButton(icon = Icons.Filled.Close, label = "к камере") {
                            frozen = null
                            frozenFile = null
                            quarterTurns = 0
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
                        Text(
                            "щипок — увеличить · палец — сдвинуть",
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp),
                            color = Color(0xFF78909C),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        CameraReportButton(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            enabled = report.isNotBlank(),
                            onClick = { showReport = true }
                        )
                    }
                }
            }
        }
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
}

@Composable
private fun CameraReportButton(modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color(0x66000000),
            contentColor = Color.White
        )
    ) {
        Icon(Icons.Filled.Info, contentDescription = "Паспорт камеры")
    }
}

@Composable
private fun FrozenImage(
    bitmap: Bitmap,
    inverted: Boolean,
    contrast: Float,
    rotationQuarterTurns: Int,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(rotationQuarterTurns) { offset = Offset.Zero }
    BoxWithConstraints(modifier) {
        // Для поворота на 90°/270° кадр меряется с переставленными сторонами,
        // иначе он обрезался бы по ширине экрана.
        val turned = rotationQuarterTurns % 2 != 0
        val frameWidth = if (turned) maxHeight else maxWidth
        val frameHeight = if (turned) maxWidth else maxHeight
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = if (inverted || contrast != 1f) {
                ColorFilter.colorMatrix(ComposeColorMatrix(colorMatrixValues(inverted, contrast)))
            } else {
                null
            },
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
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        scale = (scale * gestureZoom).coerceIn(1f, 8f)
                        offset += pan
                    }
                }
                .rotate(90f * rotationQuarterTurns)
        )
    }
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

private fun decodeSampled(file: File, maxSide: Int = 3200): Bitmap? {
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
    return applyExifOrientation(decoded, orientation)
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
