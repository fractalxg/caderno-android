package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal enum class CoverFinish(val label: String) {
    BACKGROUND("Fundo"), SURFACE("Tonal"), ACCENT("Destaque");

    fun color(palette: AppPalette): Color = when (this) {
        BACKGROUND -> palette.background
        SURFACE -> palette.tint
        ACCENT -> palette.accent
    }
}

private data class CoverMark(val points: List<Offset>, val strength: Float, val filled: Boolean = false)

private val coverPatterns = AppPalette.entries.associateWith { palette ->
    val random = Random(310 + palette.ordinal)
    fun point(x: Float, y: Float) = Offset(x, y)
    fun curve(count: Int = 36, step: (Float) -> Offset) = List(count + 1) { step(it.toFloat() / count) }
    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, tilt: Float = 0f) = curve { t ->
        val angle = t * 2f * PI.toFloat()
        val x = rx * cos(angle)
        val y = ry * sin(angle)
        point(cx + x * cos(tilt) - y * sin(tilt), cy + x * sin(tilt) + y * cos(tilt))
    }
    fun waves(count: Int, amplitude: Float, frequency: Float) = List(count) { i ->
        CoverMark(curve { t -> point(0.12f + t * 0.76f, (i + 1f) / (count + 1f) +
            amplitude * sin(t * frequency + i * 0.58f)) }, if (i % 3 == 0) 0.23f else 0.12f)
    }
    fun speckles(count: Int, band: Boolean = false) = List(count) {
        val x = 0.13f + random.nextFloat() * 0.74f
        val rawY = random.nextFloat()
        val y = if (band) 0.29f + x * 0.42f + (rawY - 0.5f) * 0.27f else 0.10f + rawY * 0.80f
        val r = 0.003f + random.nextFloat() * 0.017f
        CoverMark(listOf(point(x - r,y), point(x,y-r), point(x+r,y), point(x,y+r)), 0.12f + r * 8f, true)
    }
    fun branches(count: Int, leaning: Boolean) = buildList {
        repeat(count) { i ->
            val x = (i + 1f) / (count + 1f)
            val bend = if (leaning) 0.09f else 0.035f
            add(CoverMark(curve { t -> point(x + bend * sin(t * 5f + i), 0.89f - t * 0.66f) }, 0.23f))
            for (j in 1..4) {
                val y = 0.87f - j * 0.12f
                val dx = if ((j + i) % 2 == 0) 0.07f else -0.07f
                add(CoverMark(listOf(point(x, y), point(x + dx * 0.6f, y - 0.06f),
                    point(x + dx, y - 0.13f)), 0.19f))
            }
        }
    }
    fun kelp() = buildList {
        repeat(6) { strand ->
            val x = 0.17f + strand * 0.13f
            fun stem(y: Float) = x + 0.029f * sin(y * 13f + strand * 0.75f)
            add(CoverMark(curve { t -> val y = 0.12f + t * 0.74f; point(stem(y), y) }, 0.33f))
            repeat(7) { leaf ->
                val y = 0.24f + leaf * 0.083f
                val side = if ((leaf + strand) % 2 == 0) 1 else -1
                add(CoverMark(curve { t ->
                    val angle = t * PI.toFloat() * 2f
                    point(stem(y) + side * 0.055f * (1f - cos(angle)),
                        y - 0.075f * (1f - cos(angle)) / 2f + 0.017f * sin(angle))
                }, 0.23f, true))
            }
        }
    }
    fun reef() = buildList {
        repeat(5) { fan ->
            val root = 0.19f + fan * 0.154f
            val bottom = 0.81f + (fan % 2) * 0.057f
            repeat(8) { branch ->
                val reach = (branch - 3.5f) * 0.039f
                val height = 0.30f + (3.5f - kotlin.math.abs(branch - 3.5f)) * 0.075f
                add(CoverMark(curve { t -> point(root + reach * t * t, bottom - t * height) }, 0.33f))
                for (twig in 1..4) {
                    val t = (twig + 1f) / 6f
                    val x = root + reach * t * t
                    val y = bottom - t * height
                    val side = if ((twig + branch) % 2 == 0) 1 else -1
                    add(CoverMark(listOf(point(x,y), point(x + side * 0.013f,y-0.025f),
                        point(x + side * 0.033f,y-0.054f)), 0.22f))
                }
            }
        }
    }
    when (palette) {
        AppPalette.LAVENDER -> waves(10, 0.048f, 7f) + speckles(18)
        AppPalette.COBALT -> listOf(CoverMark(oval(0.5f,0.48f,0.31f,0.28f),0.26f)) +
            List(5) { CoverMark(oval(0.5f,0.48f,0.31f,0.05f + it * 0.037f,0.35f),0.15f) }
        AppPalette.PEONY -> waves(13, 0.11f, 4f)
        AppPalette.GRAPHITE -> List(12) {
            val x = 0.15f + random.nextFloat() * 0.70f
            val y = 0.14f + random.nextFloat() * 0.72f
            CoverMark(oval(x,y,0.028f + random.nextFloat() * 0.034f,0.03f),0.21f)
        }
        AppPalette.APRICOT -> waves(6, 0.06f, 5f) + speckles(35)
        AppPalette.OCEAN -> waves(7, 0.04f, 12f)
        AppPalette.FOREST -> branches(5, true)
        AppPalette.TERRACOTTA -> branches(4, false) + speckles(14)
        AppPalette.JUNIPER -> List(9) {
            CoverMark(oval(0.47f,0.54f,0.05f + it*0.039f,0.028f + it*0.025f,-0.18f),0.20f)
        }
        AppPalette.HONEY -> waves(16, 0.015f, 9f)
        AppPalette.MIDNIGHT -> speckles(62, band = true)
        AppPalette.PLUM -> List(5) { CoverMark(oval(0.50f,0.50f,0.10f + it*0.051f,0.035f + it*0.031f,-0.85f),0.23f) }
        AppPalette.EMBER -> List(18) { i ->
            val a = i * PI.toFloat() / 9f
            CoverMark(curve { t -> point(0.5f + cos(a + t * 0.42f) * t * 0.35f,
                0.5f + sin(a + t * 0.42f) * t * (0.28f + (i % 4) * 0.032f)) }, 0.20f)
        }
        AppPalette.ONYX -> List(7) { CoverMark(oval(0.52f,0.49f,0.20f + it * 0.017f,0.19f + it * 0.020f),0.17f) } + speckles(13)
        AppPalette.INDIGO -> listOf(CoverMark(oval(0.50f,0.48f,0.16f,0.16f),0.24f)) +
            List(9) { CoverMark(oval(0.50f,0.50f,0.22f + it*0.016f,0.043f + it*0.004f,-0.45f),0.19f) }
        AppPalette.PINE -> kelp()
        AppPalette.AUBERGINE -> List(20) { i ->
            val x = 0.15f + (i % 5) * 0.17f
            val y = 0.19f + (i / 5) * 0.19f
            CoverMark(oval(x,y,0.045f + (i%3)*0.006f,0.040f),0.19f)
        }
        AppPalette.DEEP_TEAL -> speckles(68)
        AppPalette.WINE -> reef() + speckles(20)
        AppPalette.BRONZE -> waves(10, 0.035f, 13f) + speckles(18, band = true)
    }
}

private val finishPatterns = AppPalette.entries.associateWith { palette ->
    val offset = palette.ordinal * 0.57f
    val backgroundRandom = Random(761 + palette.ordinal * 29)
    val background = List(50) {
        val x = 0.12f + backgroundRandom.nextFloat() * 0.76f
        val y = 0.10f + backgroundRandom.nextFloat() * 0.80f
        val r = 0.007f + backgroundRandom.nextFloat() * 0.018f
        if (palette.ocean) CoverMark(List(13) { step ->
            val angle = step * 2f * PI.toFloat() / 12f
            Offset(x + cos(angle) * r, y + sin(angle) * r)
        }, 0.16f)
        else CoverMark(listOf(Offset(x - r,y), Offset(x,y-r), Offset(x+r,y), Offset(x,y+r)), 0.16f, true)
    }
    val tonal = List(10) { row ->
        val samples = List(32) { sample ->
            val t = sample / 31f
            if (palette.ocean) {
                Offset(0.12f + 0.76f * t, 0.16f + row * 0.074f +
                    sin(t * (8f + palette.ordinal % 5) + offset + row * 0.37f) * 0.05f)
            } else {
                val angle = t * (PI.toFloat() * 1.68f) + offset
                val radius = 0.085f + row * 0.031f
                Offset(0.50f + cos(angle) * radius, 0.50f + sin(angle) * radius * 0.87f)
            }
        }
        CoverMark(samples, if (row % 3 == 0) 0.25f else 0.14f)
    }
    mapOf(CoverFinish.BACKGROUND to background, CoverFinish.SURFACE to tonal,
        CoverFinish.ACCENT to coverPatterns.getValue(palette))
}

internal fun DrawScope.drawCoverPattern(palette: AppPalette, base: Color, lineWidth: Float, finish: CoverFinish = CoverFinish.ACCENT,
                                       contrast: Float = 1f,
                                       project: (Offset) -> Offset) {
    val tone = if (base.luminance() < 0.38f) Color.White else Color(0xFF232039)
    for (mark in finishPatterns.getValue(palette).getValue(finish)) {
        val path = Path()
        for ((index, point) in mark.points.withIndex()) {
            val projected = project(point)
            if (index == 0) path.moveTo(projected.x, projected.y) else path.lineTo(projected.x, projected.y)
        }
        if (mark.filled) {
            path.close()
            drawPath(path, tone.copy(alpha = (mark.strength * contrast).coerceAtMost(0.80f)))
        } else {
            drawPath(path, tone.copy(alpha = (mark.strength * contrast).coerceAtMost(0.80f)),
                style = androidx.compose.ui.graphics.drawscope.Stroke(lineWidth, cap = StrokeCap.Round))
        }
    }
}
internal fun DrawScope.drawBindingTexture(palette: AppPalette, cover: Color, side: Float, edge: Float) {
    for (x in listOf(0f, size.width - side)) {
        clipRect(x, 0f, x + side, size.height) {
            drawCoverPattern(palette, cover, side * 0.115f, contrast = 1.6f) { p ->
                Offset(x + p.x * side, p.y * size.height)
            }
        }
    }
    for (y in listOf(0f, size.height - edge)) {
        clipRect(0f, y, size.width, y + edge) {
            drawCoverPattern(palette, cover, edge * 0.13f, contrast = 1.6f) { p ->
                Offset(p.x * size.width, y + p.y * edge)
            }
        }
    }
}
