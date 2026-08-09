package com.adrianczuczka.audiostreamplayer.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    private val engine = DemoEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = DemoColors) {
                DemoScreen(engine)
            }
        }
    }

    override fun onDestroy() {
        engine.dispose()
        super.onDestroy()
    }
}

private val DemoColors = lightColorScheme(
    primary = Color(0xFF00696E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF0F5),
    onPrimaryContainer = Color(0xFF002022),
    secondaryContainer = Color(0xFFCCE7E9),
    onSecondaryContainer = Color(0xFF051F21),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DemoScreen(engine: DemoEngine) {
    val ui by engine.uiState.collectAsState()
    var jitter by remember { mutableStateOf(engine.jitterEnabled) }
    var volume by remember { mutableFloatStateOf(1f) }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("audio-stream-player")
                    Text(
                        "Android · Jetpack Compose",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            })
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        ui.stateName.lowercase(),
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text("buffered: ${String.format(Locale.US, "%.2f", ui.bufferedMs / 1000.0)}s")
                Text("underruns: ${ui.underruns}")
            }
            Spacer(Modifier.height(8.dp))
            BufferWave(amplitude = min(ui.bufferedMs / 300f, 1f))
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = engine::streamUtterance,
                    enabled = !ui.streaming,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Stream utterance")
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { if (ui.stateName == "PLAYING") engine.pause() else engine.resume() },
                    enabled = ui.stateName != "IDLE",
                ) {
                    Text(if (ui.stateName == "PLAYING") "Pause" else "Resume")
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = engine::stop,
                    enabled = ui.stateName != "IDLE",
                ) {
                    Text("Stop")
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Simulate network jitter")
                Spacer(Modifier.weight(1f))
                Switch(checked = jitter, onCheckedChange = {
                    jitter = it
                    engine.jitterEnabled = it
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Volume")
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        engine.setVolume(it)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(ui.log) { line ->
                    Text(line, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * Buffered-audio gauge drawn as a travelling wave: flat when the buffer is
 * empty, full height at 300ms buffered.
 */
@Composable
private fun BufferWave(amplitude: Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "phase",
    )
    val amp by animateFloatAsState(amplitude, tween(250), label = "amp")
    val color = MaterialTheme.colorScheme.primary

    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        val mid = size.height / 2
        val maxAmp = size.height / 2 - 4.dp.toPx()

        fun wave(a: Float, phaseOffset: Float, alpha: Float, strokeWidth: Float) {
            val path = Path()
            var x = 0f
            while (x <= size.width) {
                val t = x / size.width
                // Taper toward the edges so the wave fades out at both ends.
                val taper = sin(PI * t).toFloat()
                val y = mid + a * maxAmp * taper *
                    sin(2 * PI * (2.5f * t - phase) + phaseOffset).toFloat()
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 3f
            }
            drawPath(path, color.copy(alpha = alpha), style = Stroke(strokeWidth, cap = StrokeCap.Round))
        }

        wave(amp, 0f, 1f, 2.5.dp.toPx())
        wave(amp * 0.6f, (PI / 2).toFloat(), 0.35f, 2.dp.toPx())
    }
}
