package io.github.fractalxg.caderno

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.roundToInt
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

private data class BookPart(val faces: List<BookFace>, val hinge: Float, val swing: Float, val leaf: Int = -1)

private val spine = BookPart(solid(-48f,-57f,-12f,-43f,57f,12f,Material.SPINE), 0f, 0f)
private val back = BookPart(solid(-43f,-57f,-12f,43f,57f,-9f,Material.COVER), -9f, -0.74f)
private val front = BookPart(solid(-43f,-57f,9f,43f,57f,12f,Material.COVER), 9f, 1f)
private val closedPaper = BookPart(solid(-43f,-53f,-9f,39f,53f,9f,Material.PAPER).filter { face ->
    face.points.any { it.z != face.points.first().z }
}, 0f, 0f)
private val loosePaper = List(12) { index ->
    val z = -8.8f + index * 1.55f
    BookPart(solid(-43f,-53f,z,39f - index * 0.13f,53f,z + 0.68f,Material.PAPER),
        z, (index - 4f) * 0.079f, index)
}

private class BookMotion {
    var yaw by mutableFloatStateOf(0.5f)
    var pitch by mutableFloatStateOf(0.15f)
    var roll by mutableFloatStateOf(0f)
    var opening by mutableFloatStateOf(0f)
    var dragging = false
    var yawSpeed = 0f
    var pitchSpeed = 0f
    private var openingSpeed = 0f
    val leaves = mutableStateListOf<Float>().apply { repeat(loosePaper.size) { add(0f) } }
    private val leafSpeed = FloatArray(loosePaper.size)

    fun frame(dt: Float) {
        if (!dragging) {
            val revolutions = (2 * PI).toFloat()
            val restingPitch = 0.15f + ((pitch - 0.15f) / revolutions).roundToInt() * revolutions
            yawSpeed += (0.68f - yawSpeed) * (1f - exp(-1.7f * dt))
            pitchSpeed = (pitchSpeed + (restingPitch - pitch) * 6f * dt) * exp(-4.4f * dt)
            yaw += yawSpeed * dt
            pitch += pitchSpeed * dt
            roll *= exp(-1.4f * dt)
        }
        val speed = hypot(yawSpeed, pitchSpeed)
        val gravity = hypot(sin(pitch), sin(roll) * 0.8f).coerceIn(0f, 1f)
        val movement = ((speed - 0.7f) / 5f).coerceIn(0f, 1f)
        val target = (movement * (0.42f + 0.42f * gravity) +
            if (dragging) 0.25f + gravity * 0.92f else 0f).coerceIn(0f, 1.80f)
        openingSpeed = (openingSpeed + (target - opening) * 14f * dt) * exp(-5f * dt)
        opening = (opening + openingSpeed * dt).coerceIn(0f, 1.81f)
        val fall = (sin(pitch) * cos(yaw) + cos(pitch) * sin(roll)).coerceIn(-1f, 1f)
        val wind = (yawSpeed * 0.08f + pitchSpeed * 0.04f).coerceIn(-0.5f, 0.5f)
        for (index in leaves.indices) {
            val targetLeaf = opening * (fall * (0.26f + index * 0.014f) + wind * 0.24f)
            val rate = 19f - index * 0.57f
            leafSpeed[index] = (leafSpeed[index] + (targetLeaf - leaves[index]) * rate * dt) * exp(-3.2f * dt)
            leaves[index] = (leaves[index] + leafSpeed[index] * dt).coerceIn(-0.56f, 0.56f)
        }
    }
}

private val weave = Random(238).let { random -> List(460) { Offset(random.nextFloat(), random.nextFloat()) } }

@Composable
internal fun FloatingNotebook(color: Int, paper: PaperType, modifier: Modifier = Modifier,
                              pages: List<android.graphics.Bitmap> = emptyList(), pageIndex: Int = 0) {
    val cover = Color(color)
    val finish = findCoverFinish(color)
    val textureMatrix = remember { android.graphics.Matrix() }
    val texturePaint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val motion = remember { BookMotion() }
    LaunchedEffect(motion) {
        var previous = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            motion.frame(((now - previous) / 1_000_000_000f).coerceIn(0f, 0.04f))
            previous = now
        }
    }
    Canvas(modifier.fillMaxWidth().height(162.dp).pointerInput(motion) {
        var previousTime = 0L
        detectDragGestures(
            onDragStart = {
                motion.dragging = true
                motion.yawSpeed = 0f
                motion.pitchSpeed = 0f
                previousTime = 0L
            },
            onDragEnd = { motion.dragging = false },
            onDragCancel = { motion.dragging = false }
        ) { change, delta ->
            change.consume()
            val sensitivity = PI.toFloat() / 125.dp.toPx()
            val dt = if (previousTime == 0L) 0.016f
                else ((change.uptimeMillis - previousTime) / 1000f).coerceIn(0.008f, 0.10f)
            previousTime = change.uptimeMillis
            val dx = delta.x * sensitivity
            val dy = -delta.y * sensitivity
            motion.yaw += dx
            motion.pitch += dy
            val leverX = change.position.x / size.width - 0.5f
            val leverY = change.position.y / size.height - 0.5f
            motion.roll = (motion.roll - (leverX * dy + leverY * dx) * 0.58f).coerceIn(-0.85f, 0.85f)
            motion.yawSpeed = (motion.yawSpeed * 0.56f + dx / dt * 0.44f).coerceIn(-9f, 9f)
            motion.pitchSpeed = (motion.pitchSpeed * 0.56f + dy / dt * 0.44f).coerceIn(-9f, 9f)
        }
    }) {
        val angle = motion.yaw
        val cy = cos(angle)
        val sy = sin(angle)
        val lift = sin(angle) * 1.6.dp.toPx()
        val scale = minOf(size.height / 172f, size.width / 164f)
        val origin = Offset(center.x, size.height * 0.46f + lift)
        fun rotate(point: Point3): Point3 {
            val x = point.x * cy + point.z * sy
            val z = point.z * cy - point.x * sy
            val cp = cos(motion.pitch)
            val sp = sin(motion.pitch)
            val y = point.y * cp + z * sp
            val depth = z * cp - point.y * sp
            val cr = cos(motion.roll)
            val sr = sin(motion.roll)
            return Point3(x * cr - y * sr, x * sr + y * cr, depth)
        }
        fun project(point: Point3): Offset {
            val perspective = 225f / (225f - point.z)
            return origin + Offset(point.x, point.y) * (scale * perspective)
        }
        val bottom = project(rotate(Point3(0f, 57f, 0f)))
        val side = project(rotate(Point3(42f, 57f, 0f)))
        val contact = Offset((bottom.x + 6f * scale).coerceIn(size.width * 0.20f, size.width * 0.80f),
            (bottom.y + 12f * scale).coerceIn(size.height * 0.68f, size.height * 0.93f))
        val spread = (side - bottom).getDistance().coerceAtMost(46f * scale)
        val shadowRadius = 22f * scale + spread * 0.65f + motion.opening * 5f * scale
        rotate(motion.roll * 9f, pivot = contact) {
            scale(1f, 0.21f + abs(sin(motion.pitch)) * 0.12f, pivot = contact) {
                drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.43f),
                    0.31f to Color.Black.copy(alpha = 0.28f), 0.72f to Color.Black.copy(alpha = 0.09f),
                    1f to Color.Transparent, center = contact, radius = shadowRadius),
                    radius = shadowRadius, center = contact)
            }
        }

        val open = motion.opening
        val parts = listOf(back, spine, front) + if (open < 0.018f) listOf(closedPaper) else loosePaper
        val faces = parts.flatMap { part ->
            val leaf = if (part.leaf >= 0) motion.leaves[part.leaf] else 0f
            val bend = open * part.swing + leaf
            val c = cos(bend)
            val s = sin(bend)
            part.faces.map { face ->
                Triple(part, face, face.points.map { point ->
                    val x = point.x + 43f
                    val z = point.z - part.hinge
                    val flex = leaf * (x / 84f) * (x / 84f) * 14f
                    val sag = abs(leaf) * (x / 84f) * 4f
                    rotate(Point3(x * c - z * s - 43f, point.y + sag, x * s + z * c + part.hinge + flex))
                })
            }
        }.sortedBy { (_, _, points) -> points.sumOf { it.z.toDouble() } }
        for ((part, face, rotated) in faces) {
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
            if (face.material == Material.PAPER && face.points.all { it.z == face.points.first().z }) {
                val image = if (pages.isEmpty()) null else pages[(pageIndex + part.leaf).mod(pages.size)]
                if (image != null) {
                    val w = image.width.toFloat()
                    val h = image.height.toFloat()
                    val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
                    val dst = FloatArray(8)
                    val corners = listOf(at(0.035f, 0.025f), at(0.965f, 0.025f),
                        at(0.965f, 0.975f), at(0.035f, 0.975f))
                    for ((index, corner) in corners.withIndex()) {
                        dst[index * 2] = corner.x
                        dst[index * 2 + 1] = corner.y
                    }
                    texturePaint.alpha = (220f + (face.tone - 0.87f) * 150f).toInt().coerceIn(0, 255)
                    if (textureMatrix.setPolyToPoly(src, 0, dst, 0, 4)) {
                        drawContext.canvas.nativeCanvas.drawBitmap(image, textureMatrix, texturePaint)
                    }
                }
                for (grain in weave.take(if (image == null) 95 else 28)) {
                    drawLine(Color(0x266D5840), at(grain.x * 0.98f, grain.y),
                        at(grain.x * 0.98f + 0.012f, grain.y), scale * 0.36f)
                }
            } else if (face.material == Material.PAPER) {
                val depthAcross = face.points[0].z != face.points[1].z
                val layers = if (open < 0.018f) 18 else 3
                for (layer in 1..layers) {
                    val t = layer.toFloat() / (layers + 1)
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
                    val inside = kotlin.math.abs(z) < 10f
                    if (inside) {
                        val endpaper = Path().apply {
                            val corners = listOf(at(0.06f, 0.05f), at(0.94f, 0.05f), at(0.94f, 0.95f), at(0.06f, 0.95f))
                            moveTo(corners[0].x, corners[0].y)
                            corners.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        val lining = lerp(Color(0xFFEADCC0), cover, 0.22f)
                        drawPath(endpaper, Brush.linearGradient(listOf(lerp(lining, Color.Black, 0.22f), lining, Color(0xFFFCF0D6)),
                            start = p[0], end = p[2]))
                        for (i in 0..3) {
                            val edge = 0.095f + i * 0.014f
                            drawLine(Color(0x36755536), at(edge, 0.055f), at(edge, 0.945f), 0.62f * scale)
                        }
                        continue
                    }
                    finish?.let { (palette, _) ->
                        drawCoverPattern(palette, cover, 1.12f * scale, contrast = 1.65f) { at(it.x, it.y) }
                    }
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