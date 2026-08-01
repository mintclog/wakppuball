package com.wakppuball.app.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.components.containers.Landmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

data class HandSqueezeSample(
    val detected: Boolean,
    val squeeze: Float,
    val gesture: String = "",
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val squeezeAxisX: Float = 0f,
    val squeezeAxisY: Float = 0f,
    val squeezeAxisZ: Float = 1f,
)

class HandGestureAnalyzer(
    context: Context,
    private val onSample: (HandSqueezeSample) -> Unit,
    private val onError: (String) -> Unit,
) : ImageAnalysis.Analyzer, AutoCloseable {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)
    private var smoothedSqueeze = 0f
    private var smoothedRotationX = 0f
    private var smoothedRotationY = 0f
    private var smoothedRotationZ = 0f
    private var smoothedAxisX = 0f
    private var smoothedAxisY = 0f
    private var smoothedAxisZ = 1f
    private val recognizer: GestureRecognizer?

    init {
        recognizer = try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_FILE)
                .build()
            val options = GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.55f)
                .setMinHandPresenceConfidence(0.55f)
                .setMinTrackingConfidence(0.55f)
                .setResultListener(::onResult)
                .setErrorListener { error -> postError(error.message ?: "손 인식 오류") }
                .build()
            GestureRecognizer.createFromOptions(context, options)
        } catch (error: RuntimeException) {
            postError("손 인식 모델을 불러오지 못했습니다: ${error.message.orEmpty()}")
            null
        }
    }

    override fun analyze(imageProxy: ImageProxy) {
        val activeRecognizer = recognizer
        if (closed.get() || activeRecognizer == null) {
            imageProxy.close()
            return
        }

        val frameTime = SystemClock.uptimeMillis()
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val width = imageProxy.width
        val height = imageProxy.height
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        try {
            imageProxy.use {
                bitmap.copyPixelsFromBuffer(it.planes[0].buffer)
            }

            val matrix = Matrix().apply {
                postRotate(rotationDegrees.toFloat())
                postScale(-1f, 1f, width / 2f, height / 2f)
            }
            val rotatedBitmap = Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.width,
                bitmap.height,
                matrix,
                true,
            )
            val mpImage = BitmapImageBuilder(rotatedBitmap).build()
            activeRecognizer.recognizeAsync(mpImage, frameTime)
        } catch (error: RuntimeException) {
            postError(error.message ?: "카메라 프레임 처리 오류")
        }
    }

    private fun onResult(result: GestureRecognizerResult, @Suppress("UNUSED_PARAMETER") input: com.google.mediapipe.framework.image.MPImage) {
        val landmarks = result.landmarks().firstOrNull()
        if (landmarks == null) {
            smoothedSqueeze *= 0.55f
            postSample(
                HandSqueezeSample(
                    detected = false,
                    squeeze = smoothedSqueeze,
                    rotationX = smoothedRotationX,
                    rotationY = smoothedRotationY,
                    rotationZ = smoothedRotationZ,
                    squeezeAxisX = smoothedAxisX,
                    squeezeAxisY = smoothedAxisY,
                    squeezeAxisZ = smoothedAxisZ,
                ),
            )
            return
        }

        updateHandPose(
            landmarks = landmarks,
            worldLandmarks = result.worldLandmarks().firstOrNull(),
        )

        val categories = result.gestures().firstOrNull().orEmpty()
        val bestGesture = categories.maxByOrNull { it.score() }
        val closedFistScore = categories
            .firstOrNull { it.categoryName() == "Closed_Fist" }
            ?.score() ?: 0f
        val openPalmScore = categories
            .firstOrNull { it.categoryName() == "Open_Palm" }
            ?.score() ?: 0f

        val geometricSqueeze = calculateGeometricSqueeze(landmarks)
        var rawSqueeze = geometricSqueeze * 0.72f + closedFistScore * 0.28f
        rawSqueeze -= openPalmScore * 0.12f
        rawSqueeze = rawSqueeze.coerceIn(0f, 1f)
        smoothedSqueeze += (rawSqueeze - smoothedSqueeze) * 0.32f

        postSample(
            HandSqueezeSample(
                detected = true,
                squeeze = smoothedSqueeze.coerceIn(0f, 1f),
                gesture = bestGesture?.categoryName().orEmpty(),
                rotationX = smoothedRotationX,
                rotationY = smoothedRotationY,
                rotationZ = smoothedRotationZ,
                squeezeAxisX = smoothedAxisX,
                squeezeAxisY = smoothedAxisY,
                squeezeAxisZ = smoothedAxisZ,
            ),
        )
    }

    private fun updateHandPose(
        landmarks: List<NormalizedLandmark>,
        worldLandmarks: List<Landmark>?,
    ) {
        if (landmarks.size < 21) return

        val palmUpX = landmarks[9].x() - landmarks[0].x()
        val palmUpY = landmarks[9].y() - landmarks[0].y()
        val roll = Math.toDegrees(atan2(-palmUpX.toDouble(), -palmUpY.toDouble())).toFloat()
        smoothedRotationZ = smoothAngle(smoothedRotationZ, roll, POSE_SMOOTHING)

        var gripAxis: Vector3? = null
        if (worldLandmarks != null && worldLandmarks.size >= 21) {
            val side = glVector(worldLandmarks[17], worldLandmarks[5]).normalized()
            val up = glVector(worldLandmarks[0], worldLandmarks[9]).normalized()
            var normal = side.cross(up).normalized()
            if (
                normal.x * smoothedAxisX +
                normal.y * smoothedAxisY +
                normal.z * smoothedAxisZ < 0f
            ) {
                normal = normal * -1f
            }
            gripAxis = normal

            val yaw = Math.toDegrees(atan2(normal.x.toDouble(), normal.z.toDouble()))
                .toFloat()
                .coerceIn(-58f, 58f)
            val pitch = -Math.toDegrees(atan2(normal.y.toDouble(), normal.z.toDouble()))
                .toFloat()
                .coerceIn(-48f, 48f)
            smoothedRotationX += (pitch - smoothedRotationX) * POSE_SMOOTHING
            smoothedRotationY += (yaw - smoothedRotationY) * POSE_SMOOTHING
        }

        // Grip force mainly travels through the palm normal. Unlike fingertip
        // distances, this axis remains stable when the hand closes into a fist.
        var rawAxis = gripAxis ?: calculateFallbackGripAxis(landmarks)
        if (
            rawAxis.x * smoothedAxisX +
            rawAxis.y * smoothedAxisY +
            rawAxis.z * smoothedAxisZ < 0f
        ) {
            rawAxis = rawAxis * -1f
        }
        smoothedAxisX += (rawAxis.x - smoothedAxisX) * AXIS_SMOOTHING
        smoothedAxisY += (rawAxis.y - smoothedAxisY) * AXIS_SMOOTHING
        smoothedAxisZ += (rawAxis.z - smoothedAxisZ) * AXIS_SMOOTHING
        val smoothedAxis = Vector3(
            smoothedAxisX,
            smoothedAxisY,
            smoothedAxisZ,
        ).normalized()
        smoothedAxisX = smoothedAxis.x
        smoothedAxisY = smoothedAxis.y
        smoothedAxisZ = smoothedAxis.z
    }

    private fun calculateGeometricSqueeze(landmarks: List<NormalizedLandmark>): Float {
        if (landmarks.size < 21) return 0f
        val wrist = landmarks[0]
        val palmSize = distance(wrist, landmarks[9]).coerceAtLeast(0.001f)

        val fingerTips = intArrayOf(8, 12, 16, 20)
        val fingerCurl = fingerTips.map { tipIndex ->
            val normalizedDistance = distance(wrist, landmarks[tipIndex]) / palmSize
            ((2.45f - normalizedDistance) / 1.35f).coerceIn(0f, 1f)
        }.average().toFloat()

        val thumbDistance = distance(landmarks[2], landmarks[4]) / palmSize
        val thumbCurl = ((1.05f - thumbDistance) / 0.62f).coerceIn(0f, 1f)

        return (fingerCurl * 0.84f + thumbCurl * 0.16f).coerceIn(0f, 1f)
    }

    private fun distance(a: NormalizedLandmark, b: NormalizedLandmark): Float {
        return hypot(a.x() - b.x(), a.y() - b.y())
    }

    private fun glVector(from: Landmark, to: Landmark): Vector3 = Vector3(
        x = to.x() - from.x(),
        y = -(to.y() - from.y()),
        z = -(to.z() - from.z()),
    )

    private fun calculateFallbackGripAxis(
        landmarks: List<NormalizedLandmark>,
    ): Vector3 {
        val thumbX = (landmarks[3].x() + landmarks[4].x()) * 0.5f
        val thumbY = (landmarks[3].y() + landmarks[4].y()) * 0.5f
        val fingerPads = intArrayOf(7, 8, 11, 12, 15, 16, 19, 20)
        val fingerX = fingerPads.map { landmarks[it].x() }.average().toFloat()
        val fingerY = fingerPads.map { landmarks[it].y() }.average().toFloat()
        var fallback = Vector3(fingerX - thumbX, -(fingerY - thumbY), 0f)
        val palmSize = distance(landmarks[0], landmarks[9]).coerceAtLeast(0.001f)
        if (fallback.length() < palmSize * 0.12f) {
            fallback = Vector3(
                landmarks[5].x() - landmarks[17].x(),
                -(landmarks[5].y() - landmarks[17].y()),
                0f,
            )
        }
        return fallback.normalized()
    }

    private fun smoothAngle(current: Float, target: Float, amount: Float): Float {
        var delta = (target - current) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return current + delta * amount
    }

    private fun postSample(sample: HandSqueezeSample) {
        if (!closed.get()) mainHandler.post { onSample(sample) }
    }

    private fun postError(message: String) {
        if (!closed.get()) mainHandler.post { onError(message) }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            recognizer?.close()
        }
    }

    companion object {
        private const val MODEL_FILE = "gesture_recognizer.task"
        private const val POSE_SMOOTHING = 0.18f
        private const val AXIS_SMOOTHING = 0.24f
    }
}

private data class Vector3(
    val x: Float,
    val y: Float,
    val z: Float,
) {
    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun normalized(): Vector3 {
        val length = length().coerceAtLeast(0.00001f)
        return Vector3(x / length, y / length, z / length)
    }

    fun cross(other: Vector3): Vector3 = Vector3(
        x = y * other.z - z * other.y,
        y = z * other.x - x * other.z,
        z = x * other.y - y * other.x,
    )

    operator fun times(value: Float): Vector3 = Vector3(x * value, y * value, z * value)
}
