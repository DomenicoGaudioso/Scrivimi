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
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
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
    val trails = remember { List(3) { mutableStateListOf<Vec2>() } }
    val stars = remember {
        val random = Random(31)
        List(110) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radius = 0.6f + random.nextFloat() * 1.7f,
                phase = random.nextFloat() * 6.28f,
                brightness = 0.18f + random.nextFloat() * 0.5f,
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
        drawSpaceGlow()
        drawStars(stars, time)
        val center = Offset(size.width / 2f, size.height * 0.44f)
        val scale = min(size.width * 0.42f, size.height * 0.30f)
        fun project(point: Vec2) = Offset(
            center.x + point.x.toFloat() * scale,
            center.y - point.y.toFloat() * scale,
        )

        drawThreeBodyTrails(trails, ::project)
        val points = simulation.bodies.map { project(it.position) }
        drawTriangle(points)
        points.forEachIndexed { index, point ->
            drawLuminousBody(point, BodyColors[index], time + index)
        }
    }
}

private fun DrawScope.drawSpaceGlow() {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x332DD4BF), Color(0x0D38BDF8), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.42f),
            radius = size.maxDimension * 0.72f,
        ),
        radius = size.maxDimension * 0.72f,
        center = Offset(size.width * 0.5f, size.height * 0.42f),
    )
}

private fun DrawScope.drawStars(stars: List<Star>, time: Float) {
    stars.forEach { star ->
        val shimmer = 0.62f + 0.38f * sin(time * 0.7f + star.phase)
        drawCircle(
            color = Color.White.copy(alpha = (star.brightness * shimmer).coerceIn(0f, 0.7f)),
            radius = star.radius,
            center = Offset(size.width * star.x, size.height * star.y),
        )
    }
}

private fun DrawScope.drawThreeBodyTrails(
    trails: List<SnapshotStateList<Vec2>>,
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
        drawPath(path, color.copy(alpha = 0.055f), style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, color.copy(alpha = 0.24f), style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawTriangle(points: List<Offset>) {
    if (points.size != 3) return
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        lineTo(points[1].x, points[1].y)
        lineTo(points[2].x, points[2].y)
        close()
    }
    drawPath(path, Color(0xFFB7E4E1).copy(alpha = 0.08f), style = Stroke(width = 1.dp.toPx()))
}

private fun DrawScope.drawLuminousBody(point: Offset, color: Color, phase: Float) {
    val pulse = 0.9f + 0.1f * sin(phase * 1.8f)
    drawCircle(color.copy(alpha = 0.035f), radius = 34.dp.toPx() * pulse, center = point)
    drawCircle(color.copy(alpha = 0.08f), radius = 21.dp.toPx() * pulse, center = point)
    drawCircle(color.copy(alpha = 0.18f), radius = 12.dp.toPx() * pulse, center = point)
    drawCircle(color, radius = 5.2.dp.toPx(), center = point)
    drawCircle(Color.White.copy(alpha = 0.9f), radius = 2.dp.toPx(), center = point)
}