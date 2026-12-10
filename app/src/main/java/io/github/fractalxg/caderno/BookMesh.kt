package io.github.fractalxg.caderno

import androidx.compose.animation.core.*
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
    solid(-43f,-57f,-12f,43f,57f,-8f,Material.COVER) +
    solid(-39f,-53f,-8f,40f,53f,8f,Material.PAPER) +
    solid(-43f,-57f,8f,43f,57f,12f,Material.COVER) +
    solid(-46f,-57f,-12f,-39f,57f,12f,Material.SPINE)

private val weave = Random(238).let { random -> List(120) { Offset(random.nextFloat(), random.nextFloat()) } }

@Composable
internal fun FloatingNotebook(color: Int, paper: PaperType, modifier: Modifier = Modifier) {
    val cover = Color(color)
    val animation = rememberInfiniteTransition(label = "Caderno")
    val phase by animation.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "Rotação e flutuação")
    Canvas(modifier.fillMaxWidth().height(162.dp)) {
        val angle = (phase * 2 * PI + 0.50).toFloat()
        val cy = cos(angle)
        val sy = sin(angle)
        val lift = sin(angle * 2f) * 4.dp.toPx()
        val scale = minOf(size.height / 150f, size.width / 164f)
        val origin = Offset(center.x, size.height * 0.45f + lift)
        val shadowCenter = Offset(center.x + 10.dp.toPx(), size.height * 0.91f)

        drawOval(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.23f),
            Color.Transparent), startX = shadowCenter.x - 58f * scale, endX = shadowCenter.x + 58f * scale),
            shadowCenter - Offset(58f * scale, 5f * scale), Size(116f * scale, 10f * scale))

        fun rotate(point: Point3): Point3 {
            val x = point.x * cy + point.z * sy
            val z = point.z * cy - point.x * sy
            val y = point.y * 0.963f + z * 0.269f
            val depth = z * 0.963f - point.y * 0.269f
            return Point3(x * 0.993f + y * 0.118f, y * 0.993f - x * 0.118f, depth)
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
                for (grain in weave) {
                    val point = at(grain.x, grain.y)
                    drawCircle(Color.White.copy(alpha = 0.11f), scale * 0.44f, point)
                }
                val z = face.points.first().z
                if (face.material == Material.COVER && face.points.all { it.z == z }) {
                    val inset = Path().apply {
                        val corners = listOf(at(0.09f,0.07f), at(0.91f,0.07f), at(0.91f,0.93f), at(0.09f,0.93f))
                        moveTo(corners[0].x, corners[0].y)
                        corners.drop(1).forEach { lineTo(it.x,it.y) }
                        close()
                    }
                    drawPath(inset, Color.White.copy(alpha = 0.29f), style = Stroke(scale))
                    if (z > 0f) for (line in 0..2) {
                        val y = 0.38f + line * 0.055f
                        drawLine(Color(0xFFFFD899), at(0.32f,y), at(if (line == 2) 0.55f else 0.68f,y), scale * 1.7f)
                    }
                }
            }
            drawPath(outline, Color.Black.copy(alpha = 0.28f), style = Stroke(scale * 0.6f))
        }
    }
}
