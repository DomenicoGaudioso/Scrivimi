package io.github.domenicogaudioso.mychat.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.domenicogaudioso.mychat.R
import kotlinx.coroutines.isActive
import kotlin.math.min
import kotlin.math.sin

private val BodyColors = listOf(
    Color(0xFFFFF4DE),
    Color(0xFFFFB36B),
    Color(0xFFB9D2FF),
)
private val DeepSpace = listOf(
    Color(0xFF000000),
    Color(0xFF01040A),
    Color(0xFF020814),
    Color(0xFF03050B),
)
private const val MAX_TRAIL_POINTS = 140
private const val SIMULATION_SPEED = 0.22



@Composable
fun ThreeBodyBackground(modifier: Modifier = Modifier, animate: Boolean = true) {
    val simulation = remember { ThreeBodySimulation.figureEight() }
    val trails = remember { List(3) { mutableListOf<Vec2>() } }
    val bodySprites = remember { BodyColors.map(::buildBodySprite) }
    val context = LocalContext.current
    val galaxy = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.space_nasa).asImageBitmap()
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
        drawImage(
            image = galaxy,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            alpha = 0.40f,
            filterQuality = FilterQuality.High,
        )
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x5500040A), Color(0xE6000308))))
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
            val diameter = (58.dp.toPx() * pulse).toInt()
            drawImage(
                image = bodySprites[index],
                dstOffset = IntOffset((point.x - diameter / 2f).toInt(), (point.y - diameter / 2f).toInt()),
                dstSize = IntSize(diameter, diameter),
                filterQuality = FilterQuality.High,
            )
        }
    }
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
        drawPath(path, color.copy(alpha = 0.022f), style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, color.copy(alpha = 0.10f), style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round))
    }
}
