package com.wakppuball.app.ui.gl

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal data class WaxBallRenderState(
    val squeeze: Float = 0f,
    val damage: Float = 0f,
    val breakProgress: Float = 0f,
    val crackSeed: Float = 0.5f,
    val primaryCrackAngle: Float = 0f,
    val secondaryCrackAngle: Float = 0f,
    val tertiaryCrackAngle: Float = 0f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val squeezeAxisX: Float = 0f,
    val squeezeAxisY: Float = 0f,
    val squeezeAxisZ: Float = 1f,
    val waxRemoval: Float = 0f,
    val shapeId: Int = 0,
    val colorArgb: Int = 0xFFFFC83D.toInt(),
    val shellColorArgb: Int = 0xFFF7F2E8.toInt(),
    val photo: Bitmap? = null,
)

internal class WaxBallGlRenderer : android.opengl.GLSurfaceView.Renderer {
    private val state = AtomicReference(WaxBallRenderState())
    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val viewProjectionMatrix = FloatArray(16)

    private var program = 0
    private var vertexBuffer: FloatBuffer? = null
    private var vertexCount = 0
    private var textureId = 0
    private var uploadedPhoto: Bitmap? = null
    private var surfaceWidth = 1
    private var surfaceHeight = 1

    fun update(newState: WaxBallRenderState) {
        state.set(newState)
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)

        val mesh = createSphereMesh(stacks = 48, slices = 72)
        vertexBuffer = ByteBuffer.allocateDirect(mesh.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(mesh)
                position(0)
            }
        vertexCount = mesh.size / FLOATS_PER_VERTEX

        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        textureId = textures[0]
        bindTexture()
        uploadSolidTexture()
        uploadedPhoto = null

        Matrix.setLookAtM(
            viewMatrix,
            0,
            0f,
            0f,
            5.2f,
            0f,
            0f,
            0f,
            0f,
            1f,
            0f,
        )
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        updateProjection()
    }

    override fun onDrawFrame(unused: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        if (program == 0 || vertexBuffer == null) return

        val current = state.get()
        if (current.photo !== uploadedPhoto) {
            bindTexture()
            if (current.photo != null && !current.photo.isRecycled) {
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, current.photo, 0)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            } else {
                uploadSolidTexture()
            }
            uploadedPhoto = current.photo
        }

        Matrix.setIdentityM(modelMatrix, 0)
        // The front camera input is mirrored, so invert roll once to keep the
        // rendered ball moving in the same clockwise direction as the user.
        Matrix.rotateM(modelMatrix, 0, -current.rotationZ, 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, current.rotationY, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, current.rotationX + 180f, 1f, 0f, 0f)
        Matrix.multiplyMM(viewProjectionMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

        GLES30.glUseProgram(program)
        bindVertexAttributes()
        setMatrixUniform("uModel", modelMatrix)
        setMatrixUniform("uViewProjection", viewProjectionMatrix)
        setFloatUniform("uSqueeze", current.squeeze.coerceIn(0f, 1f))
        setFloatUniform("uDamage", current.damage.coerceIn(0f, 1f))
        setFloatUniform("uWaxRemoval", current.waxRemoval.coerceIn(0f, 1f))
        setFloatUniform("uBreak", current.breakProgress.coerceIn(0f, 1f))
        setFloatUniform("uCrackSeed", current.crackSeed.coerceIn(0f, 1f))
        setFloatUniform("uPrimaryCrackAngle", current.primaryCrackAngle)
        setFloatUniform("uSecondaryCrackAngle", current.secondaryCrackAngle)
        setFloatUniform("uTertiaryCrackAngle", current.tertiaryCrackAngle)
        setFloatUniform("uShape", current.shapeId.toFloat())
        setVector3Uniform(
            "uSqueezeAxis",
            current.squeezeAxisX,
            current.squeezeAxisY,
            current.squeezeAxisZ,
        )

        val red = (current.colorArgb shr 16 and 0xFF) / 255f
        val green = (current.colorArgb shr 8 and 0xFF) / 255f
        val blue = (current.colorArgb and 0xFF) / 255f
        setVector3Uniform("uColor", red, green, blue)
        val shellRed = (current.shellColorArgb shr 16 and 0xFF) / 255f
        val shellGreen = (current.shellColorArgb shr 8 and 0xFF) / 255f
        val shellBlue = (current.shellColorArgb and 0xFF) / 255f
        setVector3Uniform("uShellColor", shellRed, shellGreen, shellBlue)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        bindTexture()
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTexture"), 0)
        setFloatUniform("uUsePhoto", if (current.photo != null) 1f else 0f)

        GLES30.glDepthMask(true)
        fun drawLayer(layer: Float, scale: Float, part: Float = -1f) {
            setFloatUniform("uLayer", layer)
            setFloatUniform("uScale", scale)
            setFloatUniform("uPart", part)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
        }

        if (current.shapeId == 2) {
            repeat(4) { part ->
                drawLayer(CORE_LAYER, 0.968f, part.toFloat())
            }
            repeat(4) { part ->
                drawLayer(SHELL_LAYER, 1f, part.toFloat())
            }
            drawLayer(ACCESSORY_LAYER, 1f)
        } else {
            drawLayer(CORE_LAYER, 0.978f)
            drawLayer(SHELL_LAYER, 1f)
            if (current.shapeId == 1) {
                drawLayer(ACCESSORY_LAYER, 1f)
                repeat(16) { part ->
                    drawLayer(ACCESSORY_LAYER, 1f, part.toFloat())
                }
            }
        }

        unbindVertexAttributes()
    }

    fun release() {
        if (textureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(textureId), 0)
            textureId = 0
        }
        if (program != 0) {
            GLES30.glDeleteProgram(program)
            program = 0
        }
        uploadedPhoto = null
    }

    private fun updateProjection() {
        val aspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, 45f, aspect, 0.1f, 10f)
    }

    private fun bindTexture() {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR_MIPMAP_LINEAR,
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_LINEAR,
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S,
            GLES30.GL_CLAMP_TO_EDGE,
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T,
            GLES30.GL_CLAMP_TO_EDGE,
        )
    }

    private fun uploadSolidTexture() {
        val pixel = ByteBuffer.allocateDirect(4).apply {
            put(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
            position(0)
        }
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA,
            1,
            1,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            pixel,
        )
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    }

    private fun bindVertexAttributes() {
        val buffer = vertexBuffer ?: return
        val stride = FLOATS_PER_VERTEX * Float.SIZE_BYTES
        buffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, buffer)
        buffer.position(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, buffer)
        buffer.position(6)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, buffer)
        buffer.position(8)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, buffer)
    }

    private fun unbindVertexAttributes() {
        repeat(4) { GLES30.glDisableVertexAttribArray(it) }
    }

    private fun setMatrixUniform(name: String, value: FloatArray) {
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(program, name),
            1,
            false,
            value,
            0,
        )
    }

    private fun setFloatUniform(name: String, value: Float) {
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, name), value)
    }

    private fun setVector3Uniform(name: String, x: Float, y: Float, z: Float) {
        GLES30.glUniform3f(GLES30.glGetUniformLocation(program, name), x, y, z)
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (vertexShader == 0 || fragmentShader == 0) return 0

        val createdProgram = GLES30.glCreateProgram()
        GLES30.glAttachShader(createdProgram, vertexShader)
        GLES30.glAttachShader(createdProgram, fragmentShader)
        GLES30.glLinkProgram(createdProgram)
        val status = IntArray(1)
        GLES30.glGetProgramiv(createdProgram, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link failed: ${GLES30.glGetProgramInfoLog(createdProgram)}")
            GLES30.glDeleteProgram(createdProgram)
            return 0
        }
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        return createdProgram
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun createSphereMesh(stacks: Int, slices: Int): FloatArray {
        val values = ArrayList<Float>(stacks * slices * 6 * FLOATS_PER_VERTEX)
        val fractureSeeds = createFractureSeeds(30)
        for (stack in 0 until stacks) {
            val v0 = stack.toFloat() / stacks
            val v1 = (stack + 1).toFloat() / stacks
            val theta0 = PI.toFloat() * v0
            val theta1 = PI.toFloat() * v1
            for (slice in 0 until slices) {
                val u0 = slice.toFloat() / slices
                val u1 = (slice + 1).toFloat() / slices
                val phi0 = PI.toFloat() * 2f * u0
                val phi1 = PI.toFloat() * 2f * u1
                val point00 = spherePoint(theta0, phi0)
                val point10 = spherePoint(theta1, phi0)
                val point11 = spherePoint(theta1, phi1)
                val point01 = spherePoint(theta0, phi1)
                val firstShard = fractureShard(point00, point10, point11, fractureSeeds)
                val secondShard = fractureShard(point00, point11, point01, fractureSeeds)

                addVertex(values, point00, u0, 1f - v0, firstShard)
                addVertex(values, point10, u0, 1f - v1, firstShard)
                addVertex(values, point11, u1, 1f - v1, firstShard)

                addVertex(values, point00, u0, 1f - v0, secondShard)
                addVertex(values, point11, u1, 1f - v1, secondShard)
                addVertex(values, point01, u1, 1f - v0, secondShard)
            }
        }
        return values.toFloatArray()
    }

    private data class SpherePoint(val x: Float, val y: Float, val z: Float)

    private fun spherePoint(theta: Float, phi: Float): SpherePoint {
        val sinTheta = sin(theta)
        return SpherePoint(
            x = sinTheta * cos(phi),
            y = cos(theta),
            z = sinTheta * sin(phi),
        )
    }

    private fun createFractureSeeds(count: Int): List<SpherePoint> =
        List(count) { index ->
            val y = 1f - 2f * (index + 0.5f) / count
            val radius = sqrt((1f - y * y).coerceAtLeast(0f))
            val angle = index * 2.3999632f
            SpherePoint(
                x = cos(angle) * radius,
                y = y,
                z = sin(angle) * radius,
            )
        }

    private fun fractureShard(
        first: SpherePoint,
        second: SpherePoint,
        third: SpherePoint,
        seeds: List<SpherePoint>,
    ): Float {
        val centerX = first.x + second.x + third.x
        val centerY = first.y + second.y + third.y
        val centerZ = first.z + second.z + third.z
        var nearestIndex = 0
        var nearestDot = Float.NEGATIVE_INFINITY
        seeds.forEachIndexed { index, seed ->
            val dot = centerX * seed.x + centerY * seed.y + centerZ * seed.z
            if (dot > nearestDot) {
                nearestDot = dot
                nearestIndex = index
            }
        }
        return shardValue(nearestIndex, nearestIndex * 17 + 3)
    }

    private fun addVertex(
        output: MutableList<Float>,
        point: SpherePoint,
        u: Float,
        v: Float,
        shard: Float,
    ) {
        output += point.x
        output += point.y
        output += point.z
        output += point.x
        output += point.y
        output += point.z
        output += u
        output += v
        output += shard
    }

    private fun shardValue(row: Int, column: Int): Float {
        val value = sin((row * 127.1f + column * 311.7f).toDouble()) * 43_758.5453
        return (value - kotlin.math.floor(value)).toFloat()
    }

    companion object {
        private const val TAG = "WaxBallGL"
        private const val FLOATS_PER_VERTEX = 9
        private const val CORE_LAYER = 0f
        private const val SHELL_LAYER = 1f
        private const val ACCESSORY_LAYER = 2f

        private val VERTEX_SHADER = """
            #version 300 es
            precision highp float;

            layout(location = 0) in vec3 aPosition;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;
            layout(location = 3) in float aShard;

            uniform mat4 uModel;
            uniform mat4 uViewProjection;
            uniform float uSqueeze;
            uniform float uDamage;
            uniform float uWaxRemoval;
            uniform float uBreak;
            uniform float uLayer;
            uniform float uScale;
            uniform float uShape;
            uniform float uPart;
            uniform vec3 uSqueezeAxis;

            out vec3 vNormal;
            out vec3 vPosition;
            out vec3 vObjectPosition;
            out vec2 vUv;
            out float vShard;

            vec3 roundedBoxPosition(vec3 position, vec3 scale, float exponent) {
                return sign(position) * pow(abs(position), vec3(exponent)) * scale;
            }

            float partHash(float value) {
                return fract(sin(value * 127.1 + 19.7) * 43758.5453);
            }

            void main() {
                vec3 shapedPosition = aPosition;
                vec3 shapedNormal = aNormal;
                if (uLayer > 1.5) {
                    if (uShape < 1.5) {
                        if (uPart < -0.5) {
                            vec3 stickScale = vec3(0.16, 0.48, 0.09);
                            shapedPosition = roundedBoxPosition(aPosition, stickScale, 0.62);
                            shapedPosition += vec3(0.0, 1.25, 0.0);
                            shapedNormal = normalize(aNormal / stickScale);
                        } else {
                            float nutX = mix(-0.57, 0.57, partHash(uPart + 1.1));
                            float nutY = mix(-0.78, 0.78, partHash(uPart + 8.7));
                            float nutAngle = partHash(uPart + 17.3) * 6.2831853;
                            vec3 nutScale = vec3(
                                0.040 + partHash(uPart + 2.4) * 0.022,
                                0.070 + partHash(uPart + 4.9) * 0.040,
                                0.025
                            );
                            vec3 nut = aPosition * nutScale;
                            nut.xy = mat2(
                                cos(nutAngle), -sin(nutAngle),
                                sin(nutAngle), cos(nutAngle)
                            ) * nut.xy;
                            shapedPosition = nut + vec3(nutX, nutY, -0.365);
                            shapedNormal = normalize(aNormal / nutScale);
                        }
                    } else {
                        vec3 skewerScale = vec3(0.045, 0.52, 0.045);
                        shapedPosition = aPosition * skewerScale + vec3(0.0, 1.10, 0.08);
                        shapedNormal = normalize(aNormal / skewerScale);
                    }
                } else if (uShape < 0.5) {
                    shapedPosition = aPosition;
                    shapedNormal = aNormal;
                } else if (uShape < 1.5) {
                    vec3 barScale = vec3(0.70, 1.00, 0.34);
                    shapedPosition = roundedBoxPosition(aPosition, barScale, 0.52);
                    shapedNormal = normalize(aNormal / barScale);
                } else if (uShape < 2.5) {
                    float berryPart = clamp(uPart, 0.0, 3.0);
                    float topToPoint = 0.5 - aPosition.y * 0.5;
                    float pointTaper = mix(
                        1.08,
                        0.36,
                        smoothstep(0.24, 1.0, topToPoint)
                    );
                    float berryAngle = atan(aPosition.z, aPosition.x);
                    float shoulderArea = 1.0 - smoothstep(0.36, 0.72, topToPoint);
                    float berryLobes = 0.96 + 0.10 * cos(berryAngle * 2.0) * shoulderArea;
                    float berryWidth = pointTaper * berryLobes;
                    vec3 berryScale = vec3(
                        0.34 * berryWidth,
                        0.38,
                        0.31 * berryWidth
                    );
                    shapedPosition = aPosition * berryScale;
                    shapedPosition.y = sign(aPosition.y) *
                        pow(abs(aPosition.y), 0.88) * berryScale.y;
                    shapedPosition.y += -0.66 + berryPart * 0.44;
                    shapedNormal = normalize(aNormal / berryScale);
                } else if (uShape < 3.5) {
                    vec3 truffleScale = vec3(0.84, 0.82, 0.79);
                    float roughness = 1.0 + 0.018 * sin(
                        aPosition.x * 31.0 + aPosition.y * 23.0 + aPosition.z * 17.0
                    );
                    shapedPosition = aPosition * truffleScale * roughness;
                    shapedNormal = normalize(aNormal / truffleScale);
                } else if (uShape < 4.5) {
                    float tteokVertical = aPosition.y * 0.5 + 0.5;
                    float chestnutProfile = mix(
                        0.48,
                        1.0,
                        smoothstep(0.02, 0.58, tteokVertical)
                    );
                    chestnutProfile *= mix(
                        1.0,
                        0.88,
                        smoothstep(0.82, 1.0, tteokVertical)
                    );
                    vec3 tteokScale = vec3(
                        0.92 * chestnutProfile,
                        0.74,
                        0.84 * chestnutProfile
                    );
                    float tteokAngle = atan(aPosition.z, aPosition.x);
                    float ridgeStrength = smoothstep(0.08, 0.78, tteokVertical) *
                        (1.0 - smoothstep(0.88, 1.0, tteokVertical));
                    float shellRidges = 1.0 + 0.045 * cos(tteokAngle * 10.0) * ridgeStrength;
                    float bakedShape = 1.0 + 0.022 * sin(
                        aPosition.x * 17.0 - aPosition.y * 21.0 + aPosition.z * 13.0
                    );
                    vec3 tteokPoint = aPosition * tteokScale * bakedShape;
                    tteokPoint.xz *= shellRidges;
                    bool flatBottom = tteokPoint.y > 0.59;
                    bool flatBack = tteokPoint.z > 0.52;
                    shapedPosition = tteokPoint;
                    shapedPosition.y = min(shapedPosition.y, 0.59);
                    shapedPosition.z = min(shapedPosition.z, 0.52);
                    shapedNormal = flatBottom
                        ? vec3(0.0, 1.0, 0.0)
                        : (flatBack
                            ? vec3(0.0, 0.0, 1.0)
                            : normalize(aNormal / tteokScale));
                } else if (uShape < 5.5) {
                    float majorAngle = aUv.x * 6.2831853;
                    float minorAngle = aUv.y * 6.2831853;
                    float majorRadius = 0.61;
                    float minorRadius = 0.29;
                    float ringRadius = majorRadius + minorRadius * cos(minorAngle);
                    shapedPosition = vec3(
                        ringRadius * cos(majorAngle),
                        ringRadius * sin(majorAngle),
                        minorRadius * sin(minorAngle)
                    );
                    shapedNormal = normalize(vec3(
                        cos(minorAngle) * cos(majorAngle),
                        cos(minorAngle) * sin(majorAngle),
                        sin(minorAngle)
                    ));
                } else {
                    vec3 butterScale = vec3(1.20, 0.48, 0.52);
                    shapedPosition = roundedBoxPosition(aPosition, butterScale, 0.22);
                    shapedNormal = normalize(aNormal / butterScale);
                }

                vec3 world = mat3(uModel) * (shapedPosition * uScale);
                vec3 normal = normalize(mat3(uModel) * shapedNormal);
                vec3 axis = normalize(uSqueezeAxis);

                float rawGripForce = smoothstep(0.30, 0.96, uSqueeze);
                float materialDamage = uDamage;
                float weakenedWax = pow(smoothstep(0.04, 0.95, materialDamage), 0.72);
                float compliance = mix(0.10, 1.0, weakenedWax);
                float gripForce = rawGripForce * compliance;
                float compression = max(0.52, 1.0 - 0.48 * gripForce);
                float expansion = 1.0 + 0.20 * gripForce;
                float along = dot(world, axis);
                vec3 parallelPart = axis * along;
                vec3 perpendicularPart = world - parallelPart;

                vec3 tangentReference = abs(axis.z) < 0.90
                    ? vec3(0.0, 0.0, 1.0)
                    : vec3(0.0, 1.0, 0.0);
                vec3 tangent = normalize(cross(axis, tangentReference));
                float tangentPosition = dot(world, tangent) / max(uScale, 0.01);
                float fingerBands = 0.0;
                fingerBands = max(fingerBands, 1.0 - smoothstep(0.07, 0.19, abs(tangentPosition + 0.32)));
                fingerBands = max(fingerBands, 1.0 - smoothstep(0.07, 0.19, abs(tangentPosition + 0.10)));
                fingerBands = max(fingerBands, 1.0 - smoothstep(0.07, 0.19, abs(tangentPosition - 0.12)));
                fingerBands = max(fingerBands, 1.0 - smoothstep(0.07, 0.19, abs(tangentPosition - 0.34)));

                float normalizedAlong = along / max(uScale, 0.01);
                float endContact = smoothstep(0.28, 0.90, abs(normalizedAlong));
                float fingerSide = smoothstep(-0.12, 0.34, normalizedAlong);
                float contactShape = mix(0.82, 0.72 + fingerBands * 0.28, fingerSide);
                float localCompression = 1.0 - gripForce * (
                    0.10 + 0.30 * endContact * contactShape
                );
                float centerBulge = 1.0 + gripForce * 0.055 * (1.0 - endContact);
                world = parallelPart * localCompression + perpendicularPart * expansion * centerBulge;

                vec3 normalParallel = axis * dot(normal, axis) / compression;
                vec3 normalPerpendicular = (normal - axis * dot(normal, axis)) / expansion;
                normal = normalize(normalParallel + normalPerpendicular);

                bool attachedIceCreamNut = uLayer > 1.5 &&
                    uShape > 0.5 && uShape < 1.5 && uPart >= -0.5;
                if ((uLayer > 0.5 && uLayer < 1.5) || attachedIceCreamNut) {
                    float progressiveBreak = max(
                        max(uBreak, uWaxRemoval),
                        smoothstep(0.14, 0.96, uDamage) * 0.78
                    );
                    float detach = smoothstep(
                        0.12 + aShard * 0.43,
                        0.54 + aShard * 0.38,
                        progressiveBreak
                    );
                    detach = max(
                        detach,
                        smoothstep(0.02 + aShard * 0.58, 0.34 + aShard * 0.55, uWaxRemoval)
                    );
                    float falling = smoothstep(0.68, 0.94, aShard) * detach;
                    falling *= max(
                        smoothstep(0.82, 1.0, uDamage),
                        smoothstep(0.08, 0.92, uWaxRemoval)
                    ) * (0.18 + max(uBreak, uWaxRemoval) * 0.62);
                    world += normal * detach * (0.010 + aShard * 0.032);
                    world.x += (aShard - 0.5) * falling * 0.13;
                    world.y -= falling * progressiveBreak * progressiveBreak * (
                        0.24 + aShard * 0.20
                    );
                }

                vNormal = normal;
                vPosition = world;
                vObjectPosition = shapedPosition;
                vUv = aUv;
                vShard = aShard;
                gl_Position = uViewProjection * vec4(world, 1.0);
            }
        """.trimIndent()

        private val FRAGMENT_SHADER = """
            #version 300 es
            precision highp float;

            uniform vec3 uColor;
            uniform vec3 uShellColor;
            uniform sampler2D uTexture;
            uniform float uUsePhoto;
            uniform float uDamage;
            uniform float uWaxRemoval;
            uniform float uBreak;
            uniform float uLayer;
            uniform float uShape;
            uniform float uPart;
            uniform float uCrackSeed;
            uniform float uPrimaryCrackAngle;
            uniform float uSecondaryCrackAngle;
            uniform float uTertiaryCrackAngle;

            in vec3 vNormal;
            in vec3 vPosition;
            in vec3 vObjectPosition;
            in vec2 vUv;
            in float vShard;
            out vec4 fragColor;

            float segmentDistance(vec2 p, vec2 a, vec2 b) {
                vec2 pa = p - a;
                vec2 ba = b - a;
                float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
                return length(pa - ba * h);
            }

            float crackSegment(
                vec2 p,
                vec2 a,
                vec2 b,
                float threshold,
                float damageLevel
            ) {
                float reveal = smoothstep(threshold, threshold + 0.12, damageLevel);
                float width = mix(0.0042, 0.0170, damageLevel);
                float line = 1.0 - smoothstep(width * 0.55, width, segmentDistance(p, a, b));
                return line * reveal;
            }

            float seedHash(float value) {
                return fract(sin(value * 127.1) * 43758.5453);
            }

            vec2 randomCrackSpace(
                vec2 p,
                float seed,
                float sizeScale,
                float crackAngle,
                float directionOffset
            ) {
                vec2 randomCenter = vec2(
                    0.28 + seedHash(seed + 1.7) * 0.44,
                    0.30 + seedHash(seed + 8.3) * 0.40
                );
                float angle = crackAngle + 1.5707963 + directionOffset;
                angle += (seedHash(seed + 3.9) - 0.5) * 0.70;
                float cosine = cos(angle);
                float sine = sin(angle);
                vec2 q = p - randomCenter;
                q = mat2(cosine, -sine, sine, cosine) * q / sizeScale;
                q += vec2(
                    sin((q.y + seed) * 19.0),
                    sin((q.x - seed) * 17.0)
                ) * 0.020;
                return q + vec2(0.5);
            }

            float crackNetwork(vec2 p, float damageLevel) {
                float c = 0.0;
                c = max(c, crackSegment(p, vec2(0.54, 0.84), vec2(0.48, 0.68), 0.08, damageLevel));
                c = max(c, crackSegment(p, vec2(0.48, 0.68), vec2(0.56, 0.56), 0.14, damageLevel));
                c = max(c, crackSegment(p, vec2(0.56, 0.56), vec2(0.49, 0.42), 0.24, damageLevel));
                c = max(c, crackSegment(p, vec2(0.49, 0.42), vec2(0.53, 0.23), 0.34, damageLevel));
                c = max(c, crackSegment(p, vec2(0.48, 0.68), vec2(0.32, 0.73), 0.28, damageLevel));
                c = max(c, crackSegment(p, vec2(0.32, 0.73), vec2(0.22, 0.65), 0.43, damageLevel));
                c = max(c, crackSegment(p, vec2(0.56, 0.56), vec2(0.72, 0.61), 0.39, damageLevel));
                c = max(c, crackSegment(p, vec2(0.72, 0.61), vec2(0.82, 0.50), 0.55, damageLevel));
                c = max(c, crackSegment(p, vec2(0.49, 0.42), vec2(0.34, 0.34), 0.51, damageLevel));
                c = max(c, crackSegment(p, vec2(0.34, 0.34), vec2(0.23, 0.39), 0.68, damageLevel));
                c = max(c, crackSegment(p, vec2(0.53, 0.23), vec2(0.68, 0.17), 0.72, damageLevel));
                c = max(c, crackSegment(p, vec2(0.72, 0.61), vec2(0.69, 0.79), 0.80, damageLevel));
                return c;
            }

            float randomCrackNetwork(vec2 p, float damageLevel) {
                float first = crackNetwork(
                    randomCrackSpace(
                        p,
                        uCrackSeed * 11.0 + 0.7,
                        0.92,
                        uPrimaryCrackAngle,
                        0.0
                    ),
                    damageLevel
                );
                float second = crackNetwork(
                    randomCrackSpace(
                        p,
                        uCrackSeed * 17.0 + 4.3,
                        0.72,
                        uSecondaryCrackAngle,
                        0.34
                    ),
                    damageLevel
                ) * smoothstep(0.34, 0.54, damageLevel);
                float third = crackNetwork(
                    randomCrackSpace(
                        p,
                        uCrackSeed * 23.0 + 8.9,
                        0.62,
                        uTertiaryCrackAngle,
                        -0.28
                    ),
                    damageLevel
                ) * smoothstep(0.62, 0.80, damageLevel);
                return max(first, max(second, third));
            }

            float surfaceNoise(vec2 p) {
                return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
            }

            float pixelGlyph(vec2 p, int glyph) {
                if (p.x < 0.0 || p.x >= 1.0 || p.y < 0.0 || p.y >= 1.0) {
                    return 0.0;
                }
                int column = clamp(int(floor(p.x * 5.0)), 0, 4);
                int row = clamp(int(floor((1.0 - p.y) * 7.0)), 0, 6);
                int bits = 0;
                if (glyph == 0) {
                    bits = row == 0 || row == 3 || row == 6 ? 30 : 17;
                } else if (glyph == 1) {
                    bits = row == 6 ? 14 : 17;
                } else if (glyph == 2) {
                    bits = row == 0 ? 31 : 4;
                } else if (glyph == 3) {
                    bits = row == 0 || row == 3 || row == 6 ? 31 : 16;
                } else {
                    bits = row == 0 || row == 3 ? 30 : (
                        row < 3 ? 17 : (row == 6 ? 17 : 18)
                    );
                }
                return float((bits >> (4 - column)) & 1);
            }

            float butterWord(vec2 p) {
                float word = 0.0;
                for (int index = 0; index < 6; index++) {
                    int glyph = index == 0 ? 0 : (
                        index == 1 ? 1 : (index == 2 || index == 3 ? 2 : (
                            index == 4 ? 3 : 4
                        ))
                    );
                    float left = -0.82 + float(index) * 0.28;
                    vec2 glyphUv = vec2(
                        (p.x - left) / 0.23,
                        (p.y + 0.24) / 0.48
                    );
                    word = max(word, pixelGlyph(glyphUv, glyph));
                }
                return word;
            }

            void main() {
                vec3 normal = normalize(vNormal);
                vec3 lightDirection = normalize(vec3(-0.42, 0.72, 0.88));
                vec3 viewDirection = normalize(vec3(0.0, 0.0, 5.2) - vPosition);
                vec3 halfDirection = normalize(lightDirection + viewDirection);
                float diffuse = max(dot(normal, lightDirection), 0.0);
                float rim = pow(1.0 - max(dot(normal, viewDirection), 0.0), 2.4);

                bool attachedIceCreamNut = uLayer > 1.5 &&
                    uShape > 0.5 && uShape < 1.5 && uPart >= -0.5;
                if (uLayer > 1.5 && !attachedIceCreamNut) {
                    if (uShape < 0.5 || uShape > 2.5) {
                        discard;
                    }
                    vec3 accessoryColor;
                    if (uShape < 1.5) {
                        accessoryColor = vec3(0.70, 0.48, 0.25);
                    } else {
                        accessoryColor = vec3(0.72, 0.48, 0.20);
                    }
                    float accessoryHighlight = pow(max(dot(normal, halfDirection), 0.0), 8.0) * 0.10;
                    vec3 accessoryShaded = accessoryColor * (0.42 + diffuse * 0.50);
                    accessoryShaded += accessoryHighlight + rim * accessoryColor * 0.08;
                    fragColor = vec4(accessoryShaded, 1.0);
                    return;
                }

                if (uLayer < 0.5) {
                    vec3 clayColor = mix(uColor, vec3(0.96, 0.94, 0.92), 0.10);
                    float materialNoise = surfaceNoise(floor(vUv * 180.0));
                    if (uShape > 1.5 && uShape < 2.5) {
                        float berryCenter = -0.66 + clamp(uPart, 0.0, 3.0) * 0.44;
                        float strawberryShade = smoothstep(
                            -0.28,
                            0.28,
                            vObjectPosition.y - berryCenter
                        );
                        clayColor = mix(vec3(0.66, 0.015, 0.035), uColor, strawberryShade);
                    } else if (uShape > 2.5 && uShape < 3.5) {
                        clayColor *= 0.80 + materialNoise * 0.34;
                    } else if (uShape > 3.5 && uShape < 4.5) {
                        clayColor = mix(uColor, vec3(1.0, 0.985, 0.94), 0.55);
                    }
                    float broadHighlight = pow(max(dot(normal, halfDirection), 0.0), 9.0) * 0.10;
                    vec3 shaded = clayColor * (0.38 + diffuse * 0.52);
                    shaded += broadHighlight + rim * clayColor * 0.12;
                    if (uShape > 1.5 && uShape < 2.5) {
                        vec2 seedGrid = vUv * vec2(34.0, 22.0);
                        vec2 seedPoint = fract(seedGrid) - vec2(0.5);
                        float seedDistance = length(seedPoint);
                        float seedDimple = 1.0 - smoothstep(0.10, 0.19, seedDistance);
                        float seedShape = 1.0 - smoothstep(0.045, 0.105, seedDistance);
                        float seedChance = step(0.62, surfaceNoise(floor(seedGrid)));
                        shaded = mix(
                            shaded,
                            shaded * 0.68,
                            seedDimple * seedChance * 0.42
                        );
                        shaded = mix(shaded, vec3(1.0, 0.80, 0.30), seedShape * seedChance * 0.78);
                    } else if (uShape > 5.5) {
                        vec2 labelPosition = vec2(
                            vObjectPosition.x / 1.20,
                            -vObjectPosition.y / 0.48
                        );
                        float labelFace = smoothstep(0.38, 0.49, abs(vObjectPosition.z));
                        float label = butterWord(labelPosition) * labelFace;
                        float smallMark = step(abs(labelPosition.x + 0.72), 0.16) *
                            step(abs(labelPosition.y - 0.34), 0.035) * labelFace;
                        shaded = mix(shaded, vec3(0.05, 0.38, 0.66), max(label, smallMark) * 0.92);
                    }
                    fragColor = vec4(shaded, 1.0);
                    return;
                }

                vec3 objectDirection = normalize(vObjectPosition);
                vec3 absoluteDirection = abs(objectDirection);
                vec2 objectCrackUv;
                if (absoluteDirection.x >= absoluteDirection.y &&
                    absoluteDirection.x >= absoluteDirection.z) {
                    objectCrackUv = vec2(objectDirection.z, objectDirection.y) * 0.5 + vec2(0.5);
                } else if (absoluteDirection.y >= absoluteDirection.z) {
                    objectCrackUv = vec2(objectDirection.x, objectDirection.z) * 0.5 + vec2(0.5);
                } else {
                    objectCrackUv = vec2(objectDirection.x, objectDirection.y) * 0.5 + vec2(0.5);
                }
                float crack = randomCrackNetwork(objectCrackUv, uDamage);
                float fineCrack = randomCrackNetwork(
                    fract(
                        objectCrackUv * vec2(1.85, 2.10) +
                        vec2(uCrackSeed * 0.37, uCrackSeed * 0.61)
                    ),
                    clamp(uDamage + uWaxRemoval * 0.34, 0.0, 1.0)
                ) * smoothstep(0.015, 0.38, uWaxRemoval);
                crack = max(crack, fineCrack * 0.92);
                float microCrack = randomCrackNetwork(
                    fract(
                        objectCrackUv * vec2(2.75, 3.10) +
                        vec2(uCrackSeed * 0.73, uCrackSeed * 0.29)
                    ),
                    clamp(uDamage + uWaxRemoval * 0.42, 0.0, 1.0)
                ) * smoothstep(0.18, 0.68, uWaxRemoval);
                crack = max(crack, microCrack * 0.86);

                float fragmentReleaseAt = 0.10 + vShard * 0.72;
                float fragmentMelt = smoothstep(
                    fragmentReleaseAt - 0.08,
                    fragmentReleaseAt + 0.12,
                    uWaxRemoval
                );
                if (uWaxRemoval >= 0.998 || fragmentMelt > 0.985) {
                    discard;
                }
                float openedCrack = mix(
                    0.92,
                    0.30,
                    smoothstep(0.24, 1.18, uDamage + uWaxRemoval * 0.38)
                );
                if (uDamage > 0.24 && crack > openedCrack) {
                    discard;
                }

                // Keep the photo upright after the requested 180-degree X model rotation.
                vec2 photoUv = vec2(fract(vUv.x - 0.25), vUv.y);
                vec3 photoColor = texture(uTexture, photoUv).rgb;
                vec3 coatedWax = mix(uShellColor, vec3(0.985, 0.975, 0.950), 0.08);
                vec3 baseColor = mix(coatedWax, photoColor, uUsePhoto);
                float grain = (surfaceNoise(floor(vUv * 240.0)) - 0.5) * 0.035;
                float shellAlpha = mix(0.82, 0.90, uUsePhoto);
                float highlightStrength = 0.12;
                if (attachedIceCreamNut) {
                    baseColor = mix(
                        vec3(0.70, 0.45, 0.19),
                        vec3(0.95, 0.73, 0.38),
                        seedHash(uPart + 4.7)
                    );
                    grain *= 0.55;
                    shellAlpha = 0.99;
                    highlightStrength = 0.08;
                } else if (uShape > 0.5 && uShape < 1.5) {
                    baseColor = uShellColor;
                    grain *= 0.38;
                    shellAlpha = 0.98;
                    highlightStrength = 0.20;
                } else if (uShape > 1.5 && uShape < 2.5) {
                    baseColor = mix(vec3(1.0, 0.97, 0.90), uShellColor, 0.38);
                    grain *= 0.12;
                    shellAlpha = 0.30;
                    highlightStrength = 0.58;
                } else if (uShape > 2.5 && uShape < 3.5) {
                    float cocoa = surfaceNoise(floor(vUv * 360.0));
                    baseColor = uShellColor * (0.66 + cocoa * 0.34);
                    grain = (cocoa - 0.5) * 0.11;
                    shellAlpha = 0.99;
                    highlightStrength = 0.025;
                } else if (uShape > 3.5 && uShape < 4.5) {
                    float toast = surfaceNoise(floor(vUv * 95.0));
                    float toastBand = 0.5 + 0.5 * sin(
                        vObjectPosition.x * 9.0 + vObjectPosition.y * 7.0 +
                        vObjectPosition.z * 11.0
                    );
                    float moldedStripe = 0.5 + 0.5 * cos(
                        atan(vObjectPosition.z, vObjectPosition.x) * 10.0
                    );
                    baseColor = mix(
                        vec3(0.82, 0.34, 0.075),
                        uShellColor,
                        0.32 + toast * 0.32 + toastBand * 0.20
                    );
                    baseColor *= 0.84 + moldedStripe * 0.16;
                    grain = (toast - 0.5) * 0.065;
                    shellAlpha = 0.98;
                    highlightStrength = 0.08;
                } else if (uShape > 5.5) {
                    baseColor = mix(uShellColor, uColor, 0.12);
                    grain *= 0.18;
                    shellAlpha = 0.46;
                    highlightStrength = 0.30;
                }
                float waxHighlight = pow(max(dot(normal, halfDirection), 0.0), 18.0) *
                    highlightStrength;
                vec3 shaded = baseColor * (0.48 + diffuse * 0.42 + grain);
                shaded += vec3(waxHighlight) + rim * baseColor * 0.10;
                vec3 crackColor = uShape > 1.5 && uShape < 2.5
                    ? vec3(0.95, 0.97, 1.0)
                    : vec3(0.065, 0.045, 0.055);
                shaded = mix(shaded, crackColor, crack * 0.94);

                float liftedEdge = smoothstep(0.2, 1.0, uBreak) * (0.025 + vShard * 0.025);
                shaded += liftedEdge * vec3(0.28, 0.20, 0.16);
                float waxAlpha = shellAlpha;
                waxAlpha *= 1.0 - fragmentMelt * 0.92;
                waxAlpha *= 1.0 - smoothstep(0.62, 1.0, uWaxRemoval) * 0.18;
                fragColor = vec4(shaded, waxAlpha);
            }
        """.trimIndent()
    }
}
