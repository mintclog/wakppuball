package com.wakppuball.app.camera

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wakppuball.app.vision.HandGestureAnalyzer
import com.wakppuball.app.vision.HandSqueezeSample
import java.util.concurrent.Executors

@Composable
fun HandCameraPreview(
    enabled: Boolean,
    onSample: (HandSqueezeSample) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnSample = rememberUpdatedState(onSample)
    val latestOnError = rememberUpdatedState(onError)

    DisposableEffect(enabled, lifecycleOwner) {
        if (!enabled) return@DisposableEffect onDispose {}

        val analysisExecutor = Executors.newSingleThreadExecutor()
        val analyzer = HandGestureAnalyzer(
            context = context.applicationContext,
            onSample = { latestOnSample.value(it) },
            onError = { latestOnError.value(it) },
        )
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var cameraProvider: ProcessCameraProvider? = null

        providerFuture.addListener(
            {
                try {
                    cameraProvider = providerFuture.get()
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, analyzer) }

                    cameraProvider?.unbindAll()
                    cameraProvider?.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        imageAnalysis,
                    )
                } catch (error: Exception) {
                    latestOnError.value(error.message ?: "전면 카메라를 열지 못했습니다.")
                }
            },
            ContextCompat.getMainExecutor(context),
        )

        onDispose {
            cameraProvider?.unbindAll()
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }
}
