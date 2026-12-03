package io.github.fractalxg.caderno

internal enum class BrushKind(val title: String, val defaultWidth: Float, val widths: ClosedFloatingPointRange<Float>, val defaultColor: Int) {
    PENCIL("Lápis", 1.8f, 0.8f..4.5f, 0xFF383531.toInt()),
    PEN("Caneta", 2.6f, 1.0f..7f, 0xFF232321.toInt()),
    HIGHLIGHTER("Marca-texto", 15f, 7f..28f, 0xFFF8C01F.toInt());

    fun diameter(width: Float, pressure: Float): Float = when (this) {
        PENCIL -> width * (0.75f + 0.48f * pressure)
        PEN -> width * (0.55f + 0.8f * pressure)
        HIGHLIGHTER -> width
    }
}
