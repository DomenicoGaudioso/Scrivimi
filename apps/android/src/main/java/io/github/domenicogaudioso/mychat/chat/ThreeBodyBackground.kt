package io.github.domenicogaudioso.mychat.chat

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val BodyColors = listOf(
    Color(0xFF5EEAD4),
    Color(0xFFFB7185),
    Color(0xFFFBBF24),
)
private val DeepSpace = listOf(
    Color(0xFF030B12),
    Color(0xFF071D27),
    Color(0xFF0B2434),
    Color(0xFF11162A),
)
private const val MAX_TRAIL_POINTS = 190
private const val SIMULATION_SPEED = 0.38

private data class Star(
    val x: Float,
    val y: Float,
    val radius: Float,
    val phase: Float,
    val brightness: Float,
)

@Composable
fun ThreeBodyBackground(modifier: Modifier = Modifier, animate: Boolean = true) {
    val simulation = remember { ThreeBodySimulation.figureEight() }
    val trails = remember { List(3) { mutableListOf<Vec2>() } }
    val stars = remember {
        val random = Random(31)
        List(96) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radius = 0.45f + random.nextFloat() * 1.8f,
                phase = random.nextFloat() * 6.28f,
                brightness = 0.12f + random.nextFloat() * 0.58f,
            )
        }
    }
    var tick by remember { mutableLongStateOf(0L) }
    val canAnimate = animate && !LocalInspectionMode.current && Build.FINGERPRINT != "robolectric"

    LaunchedEffect(simulation, canAnimate) {
        if (!canAnimate) return@LaunchedEffect
        var previousNanos = 0L
        while (isActive) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            if (previousNanos != 0L) {
                val elapsed = ((now - previousNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                simulation.advance(elapsed * SIMULATION_SPEED)
                simulation.bodies.forEachIndexed { index, body ->
                    trails[index].add(body.position)
                    if (trails[index].size > MAX_TRAIL_POINTS) trails[index].removeAt(0)
                }
            }
            previousNanos = now
            tick = now
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(DeepSpace)),
    ) {
        val time = tick / 1_000_000_000f
        drawNebulae(time)
        drawStars(stars, time)
        val center = Offset(size.width / 2f, size.height * 0.44f)
        val scale = min(size.width * 0.42f, size.height * 0.30f)
        fun project(point: Vec2) = Offset(
            center.x + point.x.toFloat() * scale,
            center.y - point.y.toFloat() * scale,
        )

        drawThreeBodyTrails(trails, ::project)
        val points = simulation.bodies.map { project(it.position) }
        points.forEachIndexed { index, point ->
            drawLuminousBody(point, BodyColors[index], time + index)
        }
    }
}

private fun DrawScope.drawNebulae(time: Float) {
    val drift = sin(time * 0.035f)
    val clouds = listOf(
        Triple(Offset(size.width * (0.40f + drift * 0.02f), size.height * 0.36f), Color(0x3D0E7490), size.maxDimension * 0.62f),
        Triple(Offset(size.width * (0.72f - drift * 0.03f), size.height * 0.48f), Color(0x261E3A8A), size.maxDimension * 0.48f),
        Triple(Offset(size.width * 0.22f, size.height * (0.58f + drift * 0.02f)), Color(0x1F9F1239), size.maxDimension * 0.40f),
    )
    clouds.forEach { (center, tint, radius) ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = tint.alpha * 0.62f), tint.copy(alpha = tint.alpha * 0.18f), Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}

private fun DrawScope.drawStars(stars: List<Star>, time: Float) {
    stars.forEach { star ->
        val shimmer = 0.58f + 0.42f * sin(time * 0.6f + star.phase)
        val center = Offset(size.width * star.x, size.height * star.y)
        val alpha = (star.brightness * shimmer).coerceIn(0f, 0.72f)
        drawCircle(Color(0xFFC7E7FF).copy(alpha = alpha * 0.16f), radius = star.radius * 3.4f, center = center)
        drawCircle(Color.White.copy(alpha = alpha), radius = star.radius, center = center)
        if (star.brightness > 0.58f) {
            val flare = star.radius * (3.2f + shimmer)
            drawLine(
                Color.White.copy(alpha = alpha * 0.28f),
                center - Offset(flare, 0f),
                center + Offset(flare, 0f),
                strokeWidth = 0.6f,
            )
            drawLine(
                Color.White.copy(alpha = alpha * 0.18f),
                center - Offset(0f, flare),
                center + Offset(0f, flare),
                strokeWidth = 0.6f,
            )
        }
    }
}

private fun DrawScope.drawThreeBodyTrails(
    trails: List<MutableList<Vec2>>,
    project: (Vec2) -> Offset,
) {
    trails.forEachIndexed { index, points ->
        if (points.size < 2) return@forEachIndexed
        val path = Path()
        points.forEachIndexed { pointIndex, point ->
            val offset = project(point)
            if (pointIndex == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
        }
        val color = BodyColors[index]
        drawPath(path, color.copy(alpha = 0.045f), style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, color.copy(alpha = 0.16f), style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
        val start = (points.size - 38).coerceAtLeast(1)
        for (i in start until points.size) {
            val fraction = (i - start).toFloat() / (points.size - start).coerceAtLeast(1)
            drawLine(
                color.copy(alpha = 0.055f + 0.20f * fraction),
                project(points[i - 1]),
                project(points[i]),
                strokeWidth = 0.8.dp.toPx() + 1.4.dp.toPx() * fraction,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawLuminousBody(point: Offset, color: Color, phase: Float) {
    val pulse = 0.94f + 0.06f * sin(phase * 1.6f)
    val core = 7.2.dp.toPx() * pulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.075f), Color.Transparent),
            center = point,
            radius = 46.dp.toPx() * pulse,
        ),
        radius = 46.dp.toPx() * pulse,
        center = point,
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, color.copy(alpha = 0.9f), color.copy(alpha = 0.22f), Color.Transparent),
            center = point - Offset(core * 0.22f, core * 0.24f),
            radius = core * 2.15f,
        ),
        radius = core * 2.15f,
        center = point,
    )
    drawCircle(
        color.copy(alpha = 0.55f),
        radius = core * 1.45f,
        center = point,
        style = Stroke(width = 0.9.dp.toPx()),
    )
    drawCircle(Color.White.copy(alpha = 0.96f), radius = core * 0.58f, center = point - Offset(core * 0.2f, core * 0.22f))
}