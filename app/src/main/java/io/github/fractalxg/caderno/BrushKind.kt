package io.github.fractalxg.caderno

internal enum class BrushKind(val title: String, val defaultWidth: Float, val widths: ClosedFloatingPointRange<Float>) {
    PENCIL("Lápis", 1.8f, 0.8f..4.5f),
    PEN("Caneta", 2.6f, 1.0f..7f),
    HIGHLIGHTER("Marca-texto", 15f, 7f..28f);

    fun diameter(width: Float, pressure: Float): Float = when (this) {
        PENCIL -> width * (0.75f + 0.48f * pressure)
        PEN -> width * (0.55f + 0.8f * pressure)
        HIGHLIGHTER -> width
    }
}
