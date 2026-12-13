package io.github.domenicogaudioso.mychat.chat

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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



@Composable
fun ThreeBodyBackground(modifier: Modifier = Modifier, animate: Boolean = true) {
    val simulation = remember { ThreeBodySimulation.figureEight() }
    val trails = remember { List(3) { mutableListOf<Vec2>() } }
    val bodySprites = remember { BodyColors.map(::buildBodySprite) }
    var backdrop by remember { mutableStateOf<ImageBitmap?>(null) }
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
            .background(Brush.verticalGradient(DeepSpace))
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) backdrop = buildBackdrop(size.width, size.height)
            },
    ) {
        val time = tick / 1_000_000_000f
        backdrop?.let {
            drawImage(it, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        val center = Offset(size.width / 2f, size.height * 0.44f)
        val scale = min(size.width * 0.42f, size.height * 0.30f)
        fun project(point: Vec2) = Offset(
            center.x + point.x.toFloat() * scale,
            center.y - point.y.toFloat() * scale,
        )

        drawThreeBodyTrails(trails, ::project)
        val points = simulation.bodies.map { project(it.position) }
        points.forEachIndexed { index, point ->
            val pulse = 0.96f + 0.04f * sin(time * 1.6f + index)
            val diameter = (88.dp.toPx() * pulse).toInt()
            drawImage(
                image = bodySprites[index],
                dstOffset = IntOffset((point.x - diameter / 2f).toInt(), (point.y - diameter / 2f).toInt()),
                dstSize = IntSize(diameter, diameter),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

private fun buildBackdrop(width: Int, height: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(
        0f, 0f, 0f, height.toFloat(),
        intArrayOf(0xFF02070D.toInt(), 0xFF071A24.toInt(), 0xFF0A2230.toInt(), 0xFF111426.toInt()),
        null,
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    val clouds = listOf(
        Triple(0.40f, 0.34f, 0xFF0E7490.toInt()),
        Triple(0.74f, 0.48f, 0xFF1E3A8A.toInt()),
        Triple(0.22f, 0.62f, 0xFF9F1239.toInt()),
    )
    clouds.forEachIndexed { index, (fx, fy, tint) ->
        val radius = maxOf(width, height) * (0.54f - index * 0.06f)
        val x = width * fx
        val y = height * fy
        paint.shader = RadialGradient(
            x, y, radius,
            intArrayOf((tint and 0x00FFFFFF) or 0x28000000, Color.Transparent.toArgb()),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(x, y, radius, paint)
    }
    val random = Random(31)
    repeat(96) {
        val x = random.nextFloat() * width
        val y = random.nextFloat() * height
        val radius = 0.45f + random.nextFloat() * 1.8f
        val alpha = (36 + random.nextFloat() * 160).toInt()
        paint.shader = null
        paint.color = (alpha shl 24) or 0xE8F4FF
        canvas.drawCircle(x, y, radius, paint)
        if (alpha > 165) {
            paint.strokeWidth = 0.55f
            paint.color = (alpha / 4 shl 24) or 0xFFFFFF
            val flare = radius * 4.2f
            canvas.drawLine(x - flare, y, x + flare, y, paint)
            canvas.drawLine(x, y - flare, x, y + flare, paint)
        }
    }
    return bitmap.asImageBitmap()
}

private fun buildBodySprite(color: Color): ImageBitmap {
    val side = 192
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val center = side / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = RadialGradient(
        center - side * 0.10f,
        center - side * 0.12f,
        side * 0.49f,
        intArrayOf(
            Color.White.toArgb(),
            color.copy(alpha = 0.94f).toArgb(),
            color.copy(alpha = 0.32f).toArgb(),
            color.copy(alpha = 0.07f).toArgb(),
            Color.Transparent.toArgb(),
        ),
        floatArrayOf(0f, 0.12f, 0.34f, 0.62f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(center, center, side * 0.49f, paint)
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = side * 0.012f
    paint.color = color.copy(alpha = 0.42f).toArgb()
    canvas.drawCircle(center, center, side * 0.20f, paint)
    return bitmap.asImageBitmap()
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
        drawPath(path, color.copy(alpha = 0.20f), style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round))
    }
}

