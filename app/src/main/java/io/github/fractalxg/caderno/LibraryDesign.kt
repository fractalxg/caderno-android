package io.github.fractalxg.caderno

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LibrarySummary(notes: Int, pages: Int, onNew: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.background
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary)))) {
        // A fan of ruled sheets along the right edge leaves room for large text.
        Canvas(Modifier.matchParentSize()) {
            val step = 12.dp.toPx()
            repeat(15) { index ->
                val x = size.width - index * step
                drawLine(ink.copy(alpha = 0.13f), Offset(x, size.height),
                    Offset(x + 90.dp.toPx(), 0f), 1.dp.toPx())
            }
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text("BIBLIOTECA", color = ink, letterSpacing = 2.sp,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(if (notes == 1) "1 nota" else "$notes notas", color = ink,
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            Text(if (pages == 1) "1 página usada" else "$pages páginas usadas", color = ink)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onNew, colors = ButtonDefaults.buttonColors(
                containerColor = ink, contentColor = colors.onBackground)) {
                Icon(painterResource(R.drawable.ic_pencil), null, Modifier.size(18.dp), tint = colors.primary)
                Spacer(Modifier.width(8.dp))
                Text("Nova nota")
            }
        }
    }
}

@Composable
internal fun CoverThumbnail(note: Note, enabled: Boolean, onPreview: () -> Unit) {
    val base = Color(note.coverColor)
    val finish = remember(note.coverColor) { findCoverFinish(note.coverColor) }
    val ink = if (base.luminance() > 0.35f) Color.Black else Color.White
    val shape = RoundedCornerShape(4.dp, 10.dp, 10.dp, 4.dp)
    Box(Modifier.size(50.dp, 66.dp).clip(shape).background(base)
        .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onPreview),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            finish?.let { (style, type) ->
                drawCoverPattern(style, base, 0.8.dp.toPx(), type) {
                    Offset(it.x * size.width, it.y * size.height)
                }
            }
            val spine = 6.dp.toPx()
            drawLine(Color.Black.copy(alpha = 0.25f), Offset(spine, 0f),
                Offset(spine, size.height), 1.5.dp.toPx())
        }
        Icon(painterResource(note.paperFor(0).type.icon), "Prévia de ${note.displayTitle}",
            Modifier.padding(start = 5.dp).size(22.dp), tint = ink)
    }
}
