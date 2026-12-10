package io.github.fractalxg.caderno

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Point3(val x: Float, val y: Float, val z: Float)

private enum class Material { COVER, SPINE, PAPER }

private data class BookFace(val points: List<Point3>, val material: Material, val tone: Float)

private fun solid(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, material: Material): List<BookFace> {
    val points = listOf(Point3(x0,y0,z0), Point3(x1,y0,z0), Point3(x1,y1,z0), Point3(x0,y1,z0),
        Point3(x0,y0,z1), Point3(x1,y0,z1), Point3(x1,y1,z1), Point3(x0,y1,z1))
    val sides = listOf(listOf(4,5,6,7), listOf(1,0,3,2), listOf(0,1,5,4),
        listOf(7,6,2,3), listOf(0,4,7,3), listOf(5,1,2,6))
    return sides.mapIndexed { index, face -> BookFace(face.map(points::get), material,
        listOf(1f, 0.87f, 1.07f, 0.77f, 0.85f, 0.94f)[index]) }
}

private val bookMesh =
    solid(-43f,-57f,-12f,43f,57f,-9f,Material.COVER) +
    solid(-43f,-53f,-9f,39f,53f,9f,Material.PAPER).filter { face ->
        face.points.any { it.z != face.points.first().z }
    } +
    solid(-43f,-57f,9f,43f,57f,12f,Material.COVER) +
    solid(-48f,-57f,-12f,-43f,57f,12f,Material.SPINE)

private val weave = Random(238).let { random -> List(460) { Offset(random.nextFloat(), random.nextFloat()) } }

@Composable
internal fun FloatingNotebook(color: Int, paper: PaperType, modifier: Modifier = Modifier) {
    val cover = Color(color)
    val fullTurn = (2 * PI).toFloat()
    var angle by remember { mutableFloatStateOf(0.5f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                if (!dragging) {
                    val seconds = ((now - previous) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    angle = (angle + seconds * fullTurn / 7f) % fullTurn
                }
                previous = now
            }
        }
    }
    Canvas(modifier.fillMaxWidth().height(162.dp).pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { dragging = true },
            onDragEnd = { dragging = false },
            onDragCancel = { dragging = false }
        ) { change, distance ->
            change.consume()
            angle = (angle + distance / 130.dp.toPx() * PI.toFloat()) % fullTurn
        }
    }) {
        val cy = cos(angle)
        val sy = sin(angle)
        val lift = sin(angle) * 1.6.dp.toPx()
        val scale = minOf(size.height / 150f, size.width / 164f)
        val origin = Offset(center.x, size.height * 0.43f + lift)
        val shadowCenter = Offset(center.x + 10.dp.toPx(), size.height * 0.91f)

        drawOval(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.23f),
            Color.Transparent), startX = shadowCenter.x - 58f * scale, endX = shadowCenter.x + 58f * scale),
            shadowCenter - Offset(58f * scale, 5f * scale), Size(116f * scale, 10f * scale))

        fun rotate(point: Point3): Point3 {
            val x = point.x * cy + point.z * sy
            val z = point.z * cy - point.x * sy
            val y = point.y * 0.988f + z * 0.154f
            val depth = z * 0.988f - point.y * 0.154f
            return Point3(x, y, depth)
        }
        fun project(point: Point3): Offset {
            val perspective = 225f / (225f - point.z)
            return origin + Offset(point.x, point.y) * (scale * perspective)
        }
        val faces = bookMesh.map { it to it.points.map(::rotate) }.sortedBy { (_, points) -> points.sumOf { it.z.toDouble() } }
        for ((face, rotated) in faces) {
            val p = rotated.map(::project)
            val a = p[1] - p[0]
            val b = p[2] - p[0]
            if (a.x * b.y - a.y * b.x <= 0.01f) continue
            val outline = Path().apply {
                moveTo(p[0].x, p[0].y)
                p.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
            val base = when (face.material) {
                Material.COVER -> cover
                Material.SPINE -> lerp(cover, Color.Black, 0.25f)
                Material.PAPER -> lerp(paper.color, Color(0xFFE5D7B4), 0.32f)
            }
            val c = if (face.tone < 1f) lerp(base, Color.Black, 1f - face.tone)
                else lerp(base, Color.White, face.tone - 1f)
            drawPath(outline, Brush.linearGradient(listOf(lerp(c, Color.White, 0.21f), c,
                lerp(c, Color.Black, 0.31f)), start = p[0], end = p[2]))
            fun at(u: Float, v: Float): Offset {
                val top = p[0] + (p[1] - p[0]) * u
                val bottom = p[3] + (p[2] - p[3]) * u
                return top + (bottom - top) * v
            }
            if (face.material == Material.PAPER) {
                val depthAcross = face.points[0].z != face.points[1].z
                for (layer in 1..18) {
                    val t = layer / 19f
                    val first = if (depthAcross) at(t, 0f) else at(0f, t)
                    val last = if (depthAcross) at(t, 1f) else at(1f, t)
                    drawLine(Color(0xFF6C5A3B).copy(alpha = if (layer % 5 == 0) 0.42f else 0.23f),
                        first, last, scale * 0.47f)
                }
            } else {
                for ((index, grain) in weave.withIndex()) {
                    val point = at(grain.x, grain.y)
                    val highlight = index % 3 == 0
                    drawCircle(
                        if (highlight) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.24f),
                        scale * (0.24f + (index % 5) * 0.07f), point)
                }
                val z = face.points.first().z
                if (face.material == Material.COVER && face.points.all { it.z == z }) {
                    val inset = Path().apply {
                        val corners = listOf(at(0.09f,0.07f), at(0.91f,0.07f), at(0.91f,0.93f), at(0.09f,0.93f))
                        moveTo(corners[0].x, corners[0].y)
                        corners.drop(1).forEach { lineTo(it.x,it.y) }
                        close()
                    }
                    drawPath(inset, Color.Black.copy(alpha = 0.42f), style = Stroke(2f * scale))
                    for (side in listOf(0.085f, 0.915f)) {
                        for (step in 0..29) {
                            val v = 0.08f + step * 0.028f
                            drawLine(lerp(c, Color(0xFFEED9B8), 0.64f), at(side, v),
                                at(side, v + 0.012f), 0.48f * scale)
                        }
                    }
                    for (side in listOf(0.065f, 0.935f)) {
                        for (step in 0..21) {
                            val u = 0.10f + step * 0.037f
                            drawLine(lerp(c, Color(0xFFEED9B8), 0.64f), at(u, side),
                                at(u + 0.015f, side), 0.48f * scale)
                        }
                    }
                    if (z > 0f) for (line in 0..2) {
                        val y = 0.38f + line * 0.055f
                        drawLine(Color(0xFFFFD899), at(0.32f,y), at(if (line == 2) 0.55f else 0.68f,y), scale * 1.7f)
                    }
                }
            }

        }
    }
}