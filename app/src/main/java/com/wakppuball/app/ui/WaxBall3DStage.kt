package com.wakppuball.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wakppuball.app.ui.gl.WaxBallGlRenderer
import com.wakppuball.app.ui.gl.WaxBallRenderState

@Composable
internal fun WaxBall3DStage(
    squeeze: Float,
    damage: Float,
    crackSeed: Float,
    primaryCrackAngle: Float,
    secondaryCrackAngle: Float,
    tertiaryCrackAngle: Float,
    rotationX: Float,
    rotationY: Float,
    rotationZ: Float,
    squeezeAxisX: Float,
    squeezeAxisY: Float,
    squeezeAxisZ: Float,
    waxRemoval: Float,
    shapeId: Int,
    color: Color,
    shellColor: Color,
    photo: Bitmap?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val surface = remember { WaxBallSurfaceView(context.applicationContext) }

    AndroidView(
        factory = { surface },
        modifier = modifier,
        update = { view ->
            view.update(
                WaxBallRenderState(
                    squeeze = squeeze,
                    damage = damage,
                    crackSeed = crackSeed,
                    primaryCrackAngle = primaryCrackAngle,
                    secondaryCrackAngle = secondaryCrackAngle,
                    tertiaryCrackAngle = tertiaryCrackAngle,
                    rotationX = rotationX,
                    rotationY = rotationY,
                    rotationZ = rotationZ,
                    squeezeAxisX = squeezeAxisX,
                    squeezeAxisY = squeezeAxisY,
                    squeezeAxisZ = squeezeAxisZ,
                    waxRemoval = waxRemoval,
                    shapeId = shapeId,
                    colorArgb = color.toArgb(),
                    shellColorArgb = shellColor.toArgb(),
                    photo = photo,
                ),
            )
        },
    )

    DisposableEffect(surface, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surface.onResume()
                Lifecycle.Event.ON_PAUSE -> surface.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            surface.onResume()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            surface.releaseRenderer()
            surface.onPause()
        }
    }
}

private class WaxBallSurfaceView(context: Context) : GLSurfaceView(context) {
    private val ballRenderer = WaxBallGlRenderer()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        preserveEGLContextOnPause = true
        setRenderer(ballRenderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun update(state: WaxBallRenderState) {
        ballRenderer.update(state)
        requestRender()
    }

    fun releaseRenderer() {
        queueEvent { ballRenderer.release() }
    }
}
