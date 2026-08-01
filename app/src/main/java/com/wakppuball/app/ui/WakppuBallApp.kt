package com.wakppuball.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wakppuball.app.R
import com.wakppuball.app.camera.HandCameraPreview
import com.wakppuball.app.feedback.FeedbackController
import com.wakppuball.app.vision.HandSqueezeSample
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.random.Random

private val BallColors = listOf(
    Color(0xFFFFC83D),
    Color(0xFFFF6B7A),
    Color(0xFF7CDCA0),
    Color(0xFF70B8FF),
    Color(0xFFB791FF),
    Color(0xFFF7F2E8),
)

private const val DAMAGE_START_SQUEEZE = 0.60f
private const val WAX_RESISTANCE_MS = 500L
private const val DAMAGE_RATE = 0.62f
private const val FULL_CRACK_DAMAGE = 0.995f
private const val WAX_REMOVAL_RATE = 0.20f

private enum class BallShape(
    val label: String,
    val renderId: Int,
    val coreColor: Color,
    val shellColor: Color,
) {
    BASIC(
        "기본",
        0,
        Color(0xFFFFC83D),
        Color(0xFFF7F2E8),
    ),
    ICE_CREAM_BAR(
        "아이스크림",
        1,
        Color(0xFFFFEAC2),
        Color(0xFF5A2818),
    ),
    STRAWBERRY_TANGHULU(
        "딸기 탕후루",
        2,
        Color(0xFFE83243),
        Color(0xFFFFF8EE),
    ),
    DUJONKU(
        "두쫀쿠",
        3,
        Color(0xFF9FAA45),
        Color(0xFF593124),
    ),
    BUTTER_TTEOK(
        "버터떡",
        4,
        Color(0xFFFFF2D6),
        Color(0xFFC66A23),
    ),
    GLAZED_DONUT(
        "글레이즈 도넛",
        5,
        Color(0xFFD9975B),
        Color(0xFFFFE7D2),
    ),
    BUTTER_SQUISHY(
        "버터 스퀴시",
        6,
        Color(0xFFF4D76C),
        Color(0xFFFFF5D8),
    ),
}

@Composable
fun WakppuBallApp() {
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var sample by remember { mutableStateOf(HandSqueezeSample(false, 0f)) }
    var selectedShape by remember { mutableStateOf(BallShape.BASIC) }
    var selectedColor by remember { mutableStateOf(BallShape.BASIC.coreColor) }
    var photoTexture by remember { mutableStateOf<Bitmap?>(null) }
    var usePhoto by remember { mutableStateOf(false) }
    var damage by remember { mutableFloatStateOf(0f) }
    var waxRemoval by remember { mutableFloatStateOf(0f) }
    var resistanceStartedAt by remember { mutableLongStateOf(0L) }
    var lastDamageUpdateAt by remember { mutableLongStateOf(0L) }
    var crackSeed by remember { mutableFloatStateOf(Random.nextFloat()) }
    var primaryCrackAngle by remember { mutableFloatStateOf(0f) }
    var secondaryCrackAngle by remember { mutableFloatStateOf(0f) }
    var tertiaryCrackAngle by remember { mutableFloatStateOf(0f) }
    var capturedCrackStages by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var pendingCameraCapture by remember { mutableStateOf(false) }

    val feedback = remember { FeedbackController(context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { feedback.close() }
    }

    val cameraPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview(),
    ) { bitmap: Bitmap? ->
        bitmap?.let {
            photoTexture = it
            usePhoto = true
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        uri?.let {
            val bitmap = decodeGalleryBitmap(context, it)
            if (bitmap != null) {
                photoTexture = bitmap
                usePhoto = true
                errorMessage = null
            } else {
                errorMessage = "사진을 불러오지 못했어요"
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraGranted = granted
        permissionRequested = true
        if (granted && pendingCameraCapture) {
            cameraPhotoLauncher.launch(null)
        }
        pendingCameraCapture = false
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted) {
            permissionRequested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val targetSqueeze = if (sample.detected) sample.squeeze else 0f
    val animatedSqueeze by animateFloatAsState(
        targetValue = targetSqueeze,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 210f),
        label = "squeeze",
    )
    LaunchedEffect(sample) {
        val now = SystemClock.uptimeMillis()
        if (!sample.detected) {
            resistanceStartedAt = 0L
            lastDamageUpdateAt = 0L
            feedback.updateSqueeze(0f, damage)
            return@LaunchedEffect
        }
        if (waxRemoval >= 1f) {
            feedback.updateSqueeze(0f, damage)
            return@LaunchedEffect
        }
        if (damage >= FULL_CRACK_DAMAGE) {
            resistanceStartedAt = 0L
            if (sample.squeeze >= DAMAGE_START_SQUEEZE) {
                if (lastDamageUpdateAt == 0L) {
                    lastDamageUpdateAt = now
                }
                val deltaSeconds = ((now - lastDamageUpdateAt) / 1000f).coerceIn(0f, 0.12f)
                lastDamageUpdateAt = now
                val force = (
                    (sample.squeeze - DAMAGE_START_SQUEEZE) /
                        (1f - DAMAGE_START_SQUEEZE)
                    ).coerceIn(0f, 1f)
                val nextRemoval = (
                    waxRemoval + deltaSeconds * WAX_REMOVAL_RATE * (0.35f + force * 0.65f)
                    ).coerceAtMost(1f)
                if (nextRemoval > waxRemoval) {
                    waxRemoval = nextRemoval
                    feedback.updateWaxRemoval(nextRemoval)
                }
            } else {
                lastDamageUpdateAt = now
            }
            return@LaunchedEffect
        }

        fun applyDamageGain(gain: Float) {
            if (gain <= 0f) return
            val previousDamage = damage
            val nextDamage = (damage + gain).coerceAtMost(1f)
            val projectedAxis = hypot(sample.squeezeAxisX, sample.squeezeAxisY)
            val currentCrackAngle = if (projectedAxis > 0.12f) {
                atan2(sample.squeezeAxisY, sample.squeezeAxisX)
            } else {
                Math.toRadians((-sample.rotationZ).toDouble()).toFloat()
            }
            when {
                capturedCrackStages == 0 -> {
                    primaryCrackAngle = currentCrackAngle
                    secondaryCrackAngle = currentCrackAngle
                    tertiaryCrackAngle = currentCrackAngle
                    capturedCrackStages = 1
                }
                capturedCrackStages == 1 && nextDamage >= 0.34f -> {
                    secondaryCrackAngle = currentCrackAngle
                    capturedCrackStages = 2
                }
                capturedCrackStages == 2 && nextDamage >= 0.62f -> {
                    tertiaryCrackAngle = currentCrackAngle
                    capturedCrackStages = 3
                }
            }
            damage = nextDamage
            if (previousDamage < 0.86f && nextDamage >= 0.86f) {
                feedback.breakBall()
            }
        }

        if (sample.squeeze >= DAMAGE_START_SQUEEZE) {
            if (resistanceStartedAt == 0L) {
                resistanceStartedAt = now
                lastDamageUpdateAt = now
            }
            val heldFor = now - resistanceStartedAt
            val deltaSeconds = ((now - lastDamageUpdateAt) / 1000f).coerceIn(0f, 0.12f)
            lastDamageUpdateAt = now
            if (heldFor >= WAX_RESISTANCE_MS) {
                val force = (
                    (sample.squeeze - DAMAGE_START_SQUEEZE) /
                        (1f - DAMAGE_START_SQUEEZE)
                    ).coerceIn(0f, 1f)
                applyDamageGain(deltaSeconds * DAMAGE_RATE * force.pow(2f))
            }
        } else {
            resistanceStartedAt = 0L
            lastDamageUpdateAt = now
        }
        feedback.updateSqueeze(sample.squeeze, damage)
    }

    if (cameraGranted) {
        HandCameraPreview(
            enabled = true,
            onSample = {
                errorMessage = null
                sample = it
            },
            onError = { errorMessage = it },
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF090B14),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Header()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                AmbientBackground()

                WaxBall3DStage(
                    squeeze = animatedSqueeze,
                    damage = damage,
                    crackSeed = crackSeed,
                    primaryCrackAngle = primaryCrackAngle,
                    secondaryCrackAngle = secondaryCrackAngle,
                    tertiaryCrackAngle = tertiaryCrackAngle,
                    rotationX = sample.rotationX,
                    rotationY = sample.rotationY,
                    rotationZ = sample.rotationZ,
                    squeezeAxisX = 0f,
                    squeezeAxisY = 1f,
                    squeezeAxisZ = 0f,
                    waxRemoval = waxRemoval,
                    shapeId = selectedShape.renderId,
                    color = if (selectedShape == BallShape.BASIC) {
                        selectedColor
                    } else {
                        selectedShape.coreColor
                    },
                    shellColor = selectedShape.shellColor,
                    photo = photoTexture.takeIf {
                        usePhoto && selectedShape == BallShape.BASIC
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )

                val isBreaking = errorMessage == null &&
                    cameraGranted &&
                    sample.detected &&
                    sample.squeeze >= DAMAGE_START_SQUEEZE
                if (!isBreaking && waxRemoval < 1f) {
                    StatusPill(
                        text = when {
                            errorMessage != null -> errorMessage!!
                            !cameraGranted && permissionRequested -> "카메라 권한이 필요해요"
                            !sample.detected -> "카메라를 향해 손바닥을 보여주세요"
                            else -> "손을 쥐어 왁뿌볼을 부숴 보세요"
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(18.dp),
                    )
                }
            }

            ControlsPanel(
                selectedShape = selectedShape,
                selectedColor = selectedColor,
                usePhoto = usePhoto && selectedShape == BallShape.BASIC,
                onShapeSelected = {
                    selectedShape = it
                    damage = 0f
                    waxRemoval = 0f
                    resistanceStartedAt = 0L
                    lastDamageUpdateAt = 0L
                    crackSeed = Random.nextFloat()
                    capturedCrackStages = 0
                    feedback.reset()
                },
                onColorSelected = { selectedColor = it },
                onPhotoClick = { showPhotoSourceDialog = true },
                onReset = {
                    damage = 0f
                    waxRemoval = 0f
                    resistanceStartedAt = 0L
                    lastDamageUpdateAt = 0L
                    crackSeed = Random.nextFloat()
                    primaryCrackAngle = 0f
                    secondaryCrackAngle = 0f
                    tertiaryCrackAngle = 0f
                    capturedCrackStages = 0
                    sample = HandSqueezeSample(false, 0f)
                    feedback.reset()
                },
            )
        }
    }

    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            title = { Text("사진 사용") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = {
                            showPhotoSourceDialog = false
                            galleryLauncher.launch("image/*")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("갤러리에서 선택")
                    }
                    TextButton(
                        onClick = {
                            showPhotoSourceDialog = false
                            if (cameraGranted) {
                                cameraPhotoLauncher.launch(null)
                            } else {
                                pendingCameraCapture = true
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("카메라로 촬영")
                    }
                    if (photoTexture != null) {
                        TextButton(
                            onClick = {
                                photoTexture = null
                                usePhoto = false
                                showPhotoSourceDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("현재 사진 제거")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhotoSourceDialog = false }) {
                    Text("취소")
                }
            },
        )
    }
}

@Composable
private fun Header() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "왁뿌볼",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1).sp,
            )
            Text(
                text = "쥐고, 돌리고, 부숴요",
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "ON-DEVICE 3D",
            color = Color(0xFF91E6B5),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(Color(0xFF183126), RoundedCornerShape(99.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun AmbientBackground() {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF4056A1).copy(alpha = 0.18f), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.28f),
                radius = size.minDimension * 0.68f,
            ),
            radius = size.minDimension * 0.68f,
            center = Offset(size.width * 0.18f, size.height * 0.28f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFC83D).copy(alpha = 0.10f), Color.Transparent),
                center = Offset(size.width * 0.82f, size.height * 0.72f),
                radius = size.minDimension * 0.50f,
            ),
            radius = size.minDimension * 0.50f,
            center = Offset(size.width * 0.82f, size.height * 0.72f),
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth(0.88f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ControlsPanel(
    selectedShape: BallShape,
    selectedColor: Color,
    usePhoto: Boolean,
    onShapeSelected: (BallShape) -> Unit,
    onColorSelected: (Color) -> Unit,
    onPhotoClick: () -> Unit,
    onReset: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = Color(0xFF141722),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            )
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "모양",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Spacer(Modifier.size(12.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BallShape.entries.forEach { shape ->
                    val selected = shape == selectedShape
                    Text(
                        text = shape.label,
                        color = if (selected) Color(0xFF10151D) else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color(0xFF262B3A)
                                },
                                shape = RoundedCornerShape(12.dp),
                            )
                            .border(
                                1.dp,
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.12f)
                                },
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { onShapeSelected(shape) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }
        }

        if (selectedShape == BallShape.BASIC) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "색상",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.weight(1f))
                BallColors.forEach { color ->
                    val selected = color == selectedColor
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(if (selected) 28.dp else 24.dp)
                            .background(color, CircleShape)
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, Color.White, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onColorSelected(color) },
                    )
                }
                Spacer(Modifier.size(7.dp))
                IconButton(
                    onClick = onPhotoClick,
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            color = if (usePhoto) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                            } else {
                                Color(0xFF262B3A)
                            },
                            shape = CircleShape,
                        )
                        .border(
                            width = 1.dp,
                            color = if (usePhoto) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.12f)
                            },
                            shape = CircleShape,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_photo),
                        contentDescription = "사진 선택",
                        tint = if (usePhoto) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("처음으로", fontWeight = FontWeight.Bold)
        }
    }
}

private fun decodeGalleryBitmap(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longestSide = maxOf(info.size.width, info.size.height).coerceAtLeast(1)
            val sampleSize = ceil(longestSide / 1600f).toInt().coerceAtLeast(1)
            decoder.setTargetSampleSize(sampleSize)
        }
    }.getOrNull()
}
