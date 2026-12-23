package org.foonix.feature.visualiser

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.foonix.core.model.AudioAnalysisFrame
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

data class ProjectMPreset(
    val id: String,
    val name: String,
    val fragmentShader: String,
    val sourcePath: String? = null,
    val isBuiltIn: Boolean = true,
)

object ProjectMPresetLibrary {
    val VERTEX_SHADER_ES30 = """
        #version 300 es
        layout(location = 0) in vec2 aPos;
        out vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.0, 1.0);
        }
    """.trimIndent()

    private const val HEADER = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform vec2 uResolution;
uniform float uTime;
uniform float uBass;
uniform float uMid;
uniform float uTreble;
uniform float uBeat;
"""

    val builtInPresets: List<ProjectMPreset> = listOf(
        ProjectMPreset(
            id = "plasma_waves",
            name = "Plasma Waves",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 uv = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    float t = uTime * (0.7 + uMid * 0.6);
                    float v = sin(uv.x * 6.0 + t + uBass * 2.5)
                            + sin(uv.y * 5.0 - t * 1.2)
                            + sin((uv.x + uv.y) * 4.5 + t * 0.8)
                            + sin(length(uv) * (8.0 + uBass * 5.0) - t * 2.0);
                    v *= 0.25;
                    vec3 col = 0.5 + 0.5 * cos(6.28318 * (v + vec3(0.0, 0.33, 0.67)) + uTreble * 1.5);
                    col *= 0.65 + 0.55 * uBeat;
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "neon_rings",
            name = "Neon Rings",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    float d = length(p);
                    float a = atan(p.y, p.x);
                    vec3 col = vec3(0.02, 0.02, 0.05);
                    for (int i = 1; i <= 5; i++) {
                        float fi = float(i);
                        float r = 0.14 * fi + sin(a * (fi + 2.0) + uTime * (0.8 + fi * 0.2)) * (0.02 + uMid * 0.06) + uBass * 0.08;
                        float glow = 0.008 / (abs(d - r) + 0.006);
                        vec3 ringCol = 0.5 + 0.5 * cos(uTime * 0.5 + fi * 1.1 + vec3(0.0, 2.0, 4.0));
                        col += ringCol * glow * (0.55 + uBeat * 0.7);
                    }
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "starfield_tunnel",
            name = "Starfield Tunnel",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    float r = max(length(p), 0.001);
                    float a = atan(p.y, p.x) / 3.14159;
                    float z = 0.45 / r + uTime * (1.2 + uBass * 1.5);
                    float grid = abs(sin(a * 14.0 + uMid * 2.0)) * abs(sin(z * 6.0));
                    float pulse = pow(max(grid, 0.0), 3.0) * (1.0 - smoothstep(0.0, 1.4, r));
                    vec3 col = mix(vec3(0.02, 0.05, 0.16), vec3(0.25, 0.85, 1.0), pulse);
                    col += vec3(1.0, 0.45, 0.8) * uTreble * smoothstep(0.5, 0.05, r) * 0.6;
                    col += vec3(0.18) * uBeat * exp(-r * 3.0);
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "fractal_pulse",
            name = "Fractal Pulse",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    vec2 z = p * (1.8 - uBass * 0.35);
                    float acc = 0.0;
                    for (int i = 0; i < 6; i++) {
                        z = abs(z) / max(dot(z, z), 0.15) - vec2(0.85 + sin(uTime * 0.3) * 0.15, 0.72 + uMid * 0.25);
                        acc += exp(-length(z) * 1.4);
                    }
                    vec3 col = 0.5 + 0.5 * cos(vec3(0.2, 1.4, 2.6) + acc * 0.8 + uTime * 0.4);
                    col *= smoothstep(0.2, 3.0, acc) * (0.75 + uBeat * 0.6 + uTreble * 0.35);
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "aurora_ribbons",
            name = "Aurora Ribbons",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 uv = vUv;
                    vec3 col = vec3(0.01, 0.03, 0.07);
                    for (int i = 0; i < 4; i++) {
                        float fi = float(i);
                        float wave = 0.5 + 0.18 * sin(uv.x * (3.0 + fi) + uTime * (0.4 + fi * 0.15) + uBass * 1.6)
                                   + 0.08 * cos(uv.x * 7.0 - uTime * 0.8 + uMid * 2.0);
                        float band = exp(-abs(uv.y - wave - (fi - 1.5) * 0.09) * (18.0 - uBeat * 5.0));
                        vec3 c = mix(vec3(0.0, 0.95, 0.6), vec3(0.45, 0.25, 1.0), fi / 3.0);
                        col += c * band * (0.5 + uTreble * 0.6);
                    }
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "audio_kaleidoscope",
            name = "Audio Kaleidoscope",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    float a = atan(p.y, p.x);
                    float r = length(p);
                    float seg = 6.28318 / 8.0;
                    a = mod(a + uTime * 0.25, seg) - seg * 0.5;
                    a = abs(a);
                    vec2 kp = vec2(cos(a), sin(a)) * r;
                    float pat = sin(kp.x * (12.0 + uBass * 6.0) - uTime * 1.4) * cos(kp.y * (12.0 + uMid * 6.0) + uTime);
                    float glow = smoothstep(0.0, 0.7, abs(pat)) * exp(-r * 0.8);
                    vec3 col = 0.5 + 0.5 * cos(vec3(0.0, 2.1, 4.2) + pat * 2.5 + uTime * 0.6 + uTreble);
                    col *= glow * (0.85 + uBeat * 0.55);
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "geometric_grid",
            name = "Geometric Grid",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    float horizon = -0.05;
                    vec3 col = mix(vec3(0.06, 0.01, 0.14), vec3(0.95, 0.35, 0.18), smoothstep(0.45, horizon, p.y));
                    if (p.y < horizon) {
                        float z = 0.35 / max(horizon - p.y, 0.01);
                        float x = p.x * z;
                        float gx = abs(fract(x * 1.6) - 0.5);
                        float gz = abs(fract(z * 1.2 - uTime * (1.4 + uBass * 1.6)) - 0.5);
                        float line = smoothstep(0.06, 0.01, min(gx, gz));
                        col = mix(vec3(0.03, 0.01, 0.06), vec3(0.1, 0.9, 1.0) * (0.8 + uBeat * 0.7), line);
                        col *= exp(-z * 0.08);
                    } else {
                        float sun = smoothstep(0.28 + uBass * 0.04, 0.25, length(p - vec2(0.0, 0.18)));
                        float stripes = step(0.15, fract(p.y * 22.0));
                        col = mix(col, vec3(1.0, 0.75, 0.2), sun * stripes);
                    }
                    fragColor = vec4(col, 1.0);
                }
            """.trimIndent(),
        ),
        ProjectMPreset(
            id = "ember_vortex",
            name = "Ember Vortex",
            fragmentShader = """
                $HEADER
                void main() {
                    vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                    float r = length(p);
                    float a = atan(p.y, p.x);
                    float swirl = sin(a * 5.0 + r * (14.0 - uBass * 4.0) - uTime * (2.2 + uMid * 1.5));
                    float heat = exp(-r * 2.0) * (0.6 + 0.4 * swirl + uBeat * 0.55);
                    vec3 col = vec3(heat * 1.7, heat * heat * 0.95, heat * heat * heat * 0.35);
                    col += vec3(0.2, 0.06, 0.02) * uTreble * abs(cos(a * 9.0 - uTime));
                    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
                }
            """.trimIndent(),
        ),
    )

    fun loadUserPresets(directoryPath: String?): List<ProjectMPreset> {
        if (directoryPath.isNullOrBlank()) return emptyList()
        val dir = File(directoryPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && (it.extension.equals("glsl", true) || it.extension.equals("milk", true)) }
            ?.sortedBy { it.name.lowercase() }
            ?.mapNotNull { file ->
                runCatching {
                    val content = file.readText()
                    val shader = if (file.extension.equals("glsl", true) && content.contains("main")) {
                        if (content.contains("#version")) content else "$HEADER\n$content"
                    } else {
                        // Safe GLSL fallback wrapper for MilkDrop .milk preset files
                        convertMilkPresetToShader(content)
                    }
                    ProjectMPreset(
                        id = "user_${file.nameWithoutExtension}",
                        name = file.nameWithoutExtension,
                        fragmentShader = shader,
                        sourcePath = file.absolutePath,
                        isBuiltIn = false,
                    )
                }.getOrNull()
            }
            .orEmpty()
    }

    private fun convertMilkPresetToShader(milkText: String): String {
        val seed = (milkText.hashCode() and 0xFF) / 255f
        val r = (0.3f + seed * 0.6f).coerceIn(0.2f, 1f)
        val g = (0.8f - seed * 0.5f).coerceIn(0.2f, 1f)
        val b = (0.4f + ((seed * 3.1f) % 0.6f)).coerceIn(0.2f, 1f)
        return """
            $HEADER
            void main() {
                vec2 p = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                float a = atan(p.y, p.x);
                float d = length(p);
                float w = sin(d * 10.0 - uTime * 1.8 + uBass * 3.0) + cos(a * 6.0 + uTime + uMid * 2.0);
                float glow = 0.5 + 0.5 * sin(w * 2.0 + uTreble * 2.0);
                vec3 col = vec3($r, $g, $b) * glow * (0.65 + uBeat * 0.5);
                fragColor = vec4(col, 1.0);
            }
        """.trimIndent()
    }
}

@Composable
fun ProjectMVisualiser(
    frame: AudioAnalysisFrame,
    modifier: Modifier = Modifier,
    userPresetDirectory: String? = null,
    initialAutoCycle: Boolean = false,
    autoCycleIntervalSec: Int = 20,
    showOverlayControls: Boolean = true,
) {
    val allPresets = remember(userPresetDirectory) {
        ProjectMPresetLibrary.builtInPresets + ProjectMPresetLibrary.loadUserPresets(userPresetDirectory)
    }
    var presetIndex by remember { mutableIntStateOf(0) }
    var autoCycle by remember { mutableStateOf(initialAutoCycle) }
    val renderer = remember { ProjectMGlRenderer() }

    LaunchedEffect(allPresets, presetIndex) {
        val active = allPresets.getOrNull(presetIndex % max(1, allPresets.size))
            ?: ProjectMPresetLibrary.builtInPresets.first()
        renderer.setFragmentShader(active.fragmentShader)
    }

    LaunchedEffect(autoCycle, autoCycleIntervalSec, allPresets.size) {
        if (autoCycle && allPresets.size > 1) {
            while (true) {
                delay(autoCycleIntervalSec.coerceIn(5, 180) * 1000L)
                presetIndex = (presetIndex + 1) % allPresets.size
            }
        }
    }

    LaunchedEffect(frame.timestampMs, frame.spectrumMagnitudes, frame.peakLeftDb, frame.peakRightDb) {
        val specs = frame.spectrumMagnitudes
        if (specs.isEmpty()) {
            renderer.updateAudio(0f, 0f, 0f, 0f)
        } else {
            fun bandEnergy(startFrac: Float, endFrac: Float): Float {
                val s = (specs.size * startFrac).toInt().coerceIn(0, specs.lastIndex)
                val e = (specs.size * endFrac).toInt().coerceIn(s, specs.lastIndex)
                var sum = 0f
                for (i in s..e) {
                    val v = specs[i]
                    sum += if (v < 0f) ((v + 72f) / 72f).coerceIn(0f, 1f) else v.coerceIn(0f, 1f)
                }
                return (sum / (e - s + 1)).coerceIn(0f, 1f)
            }
            val bass = bandEnergy(0.0f, 0.08f)
            val mid = bandEnergy(0.08f, 0.35f)
            val treble = bandEnergy(0.35f, 0.85f)
            val beat = (((max(frame.peakLeftDb, frame.peakRightDb) + 30f) / 30f)).coerceIn(0f, 1f)
            renderer.updateAudio(bass, mid, treble, beat)
        }
    }

    val activePreset = allPresets.getOrNull(presetIndex % max(1, allPresets.size))
        ?: ProjectMPresetLibrary.builtInPresets.first()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                }
            },
            onRelease = { view ->
                view.onPause()
            },
        )

        if (showOverlayControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0x9910141A))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = {
                    presetIndex = (presetIndex - 1 + allPresets.size) % allPresets.size
                }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous preset", tint = Color.White)
                }
                Text(
                    text = "${activePreset.name} (${presetIndex + 1}/${allPresets.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { autoCycle = !autoCycle }) {
                    Icon(
                        Icons.Default.Autorenew,
                        contentDescription = "Auto cycle presets",
                        tint = if (autoCycle) Color(0xFFF0A854) else Color(0x88FFFFFF),
                    )
                }
                IconButton(onClick = {
                    presetIndex = (presetIndex + 1) % allPresets.size
                }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next preset", tint = Color.White)
                }
            }
        }
    }
}

private class ProjectMGlRenderer : GLSurfaceView.Renderer {
    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    @Volatile
    private var pendingFragmentShader: String? = null

    @Volatile
    private var bass: Float = 0f

    @Volatile
    private var mid: Float = 0f

    @Volatile
    private var treble: Float = 0f

    @Volatile
    private var beat: Float = 0f

    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothTreble = 0f
    private var smoothBeat = 0f

    private var program = 0
    private var width = 1
    private var height = 1
    private var startTimeNs = System.nanoTime()
    private var uResolutionLoc = -1
    private var uTimeLoc = -1
    private var uBassLoc = -1
    private var uMidLoc = -1
    private var uTrebleLoc = -1
    private var uBeatLoc = -1

    fun setFragmentShader(fragmentSource: String) {
        pendingFragmentShader = fragmentSource
    }

    fun updateAudio(bass: Float, mid: Float, treble: Float, beat: Float) {
        this.bass = bass
        this.mid = mid
        this.treble = treble
        this.beat = beat
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        startTimeNs = System.nanoTime()
        compileProgram(pendingFragmentShader ?: ProjectMPresetLibrary.builtInPresets.first().fragmentShader)
        pendingFragmentShader = null
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = max(1, width)
        this.height = max(1, height)
        GLES30.glViewport(0, 0, this.width, this.height)
    }

    override fun onDrawFrame(gl: GL10?) {
        pendingFragmentShader?.let { src ->
            compileProgram(src)
            pendingFragmentShader = null
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (program == 0) return

        smoothBass = smoothBass * 0.72f + bass * 0.28f
        smoothMid = smoothMid * 0.75f + mid * 0.25f
        smoothTreble = smoothTreble * 0.75f + treble * 0.25f
        smoothBeat = smoothBeat * 0.65f + beat * 0.35f

        val elapsedSec = (System.nanoTime() - startTimeNs) / 1_000_000_000f
        GLES30.glUseProgram(program)
        if (uResolutionLoc >= 0) GLES30.glUniform2f(uResolutionLoc, width.toFloat(), height.toFloat())
        if (uTimeLoc >= 0) GLES30.glUniform1f(uTimeLoc, elapsedSec)
        if (uBassLoc >= 0) GLES30.glUniform1f(uBassLoc, smoothBass)
        if (uMidLoc >= 0) GLES30.glUniform1f(uMidLoc, smoothMid)
        if (uTrebleLoc >= 0) GLES30.glUniform1f(uTrebleLoc, smoothTreble)
        if (uBeatLoc >= 0) GLES30.glUniform1f(uBeatLoc, smoothBeat)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quadVertices)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
    }

    private fun compileProgram(fragmentSource: String) {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, ProjectMPresetLibrary.VERTEX_SHADER_ES30)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return
        }
        val nextProgram = GLES30.glCreateProgram()
        GLES30.glAttachShader(nextProgram, vs)
        GLES30.glAttachShader(nextProgram, fs)
        GLES30.glLinkProgram(nextProgram)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(nextProgram, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            GLES30.glDeleteProgram(nextProgram)
            return
        }
        if (program != 0) GLES30.glDeleteProgram(program)
        program = nextProgram
        uResolutionLoc = GLES30.glGetUniformLocation(program, "uResolution")
        uTimeLoc = GLES30.glGetUniformLocation(program, "uTime")
        uBassLoc = GLES30.glGetUniformLocation(program, "uBass")
        uMidLoc = GLES30.glGetUniformLocation(program, "uMid")
        uTrebleLoc = GLES30.glGetUniformLocation(program, "uTreble")
        uBeatLoc = GLES30.glGetUniformLocation(program, "uBeat")
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
