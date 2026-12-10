package io.github.fractalxg.caderno

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun FloatingNotebook(color: Int, paper: PaperType, modifier: Modifier = Modifier) {
    val cover = Color(color)
    val animation = rememberInfiniteTransition(label = "Caderno")
    val phase by animation.animateFloat(0f, 1f,
        infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "Rotação e flutuação")
    val shape = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 13.dp, bottomEnd = 13.dp)
    Box(modifier.fillMaxWidth().height(136.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.align(Alignment.BottomCenter).size(106.dp, 22.dp)) {
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent),
                center = center, radius = size.width / 2), Offset.Zero, Size(size.width, size.height))
        }
        Box(Modifier.size(84.dp, 107.dp).graphicsLayer {
            val angle = phase * 360f
            rotationY = angle
            rotationX = -12f
            rotationZ = -8f
            translationY = -5.dp.toPx() + sin(phase * 2f * PI).toFloat() * 5.dp.toPx()
            cameraDistance = 18.dp.toPx()
        }) {
            Box(Modifier.fillMaxSize().offset(4.dp, 4.dp).background(lerp(cover, Color.Black, 0.34f), shape))
            Box(Modifier.fillMaxSize().offset(3.dp, 2.dp).background(paper.color, shape))
            Surface(Modifier.fillMaxSize(), shape = shape, color = cover) {
                Box(Modifier.background(Brush.horizontalGradient(listOf(
                    lerp(cover, Color.Black, 0.36f), cover, lerp(cover, Color.White, 0.2f))))) {
                    Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(8.dp)
                        .background(Color.Black.copy(alpha = 0.15f)))
                    if (phase < 0.25f || phase > 0.75f) {
                        Icon(painterResource(paper.icon), contentDescription = null,
                            tint = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.align(Alignment.Center).size(30.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoverPicker(color: Int, paper: PaperType, onColor: (Int) -> Unit) {
    val choices = (listOf(MaterialTheme.colorScheme.primary.toArgb(), 0xFF304F9E.toInt(),
        0xFF24566B.toInt(), 0xFF853D64.toInt(), 0xFF854323.toInt(), 0xFF30364A.toInt()) + color).distinct()
    var choosing by remember { mutableStateOf(false) }
    Text("Capa dura", style = MaterialTheme.typography.titleMedium)
    FloatingNotebook(color, paper)
    OutlinedButton(onClick = { choosing = !choosing }, modifier = Modifier.fillMaxWidth()) {
        Icon(painterResource(R.drawable.ic_palette), null)
        Spacer(Modifier.width(8.dp))
        Text("Trocar cor da capa")
    }
    if (choosing) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        choices.take(7).forEachIndexed { index, choice ->
            IconToggleButton(checked = color == choice, onCheckedChange = { onColor(choice) },
                modifier = Modifier.size(32.dp)) {
                Box(Modifier.size(24.dp).background(Color(choice), CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_caderno),
                        contentDescription = "Cor da capa ${index + 1}",
                        tint = if (color == choice) Color.White else Color.Transparent,
                        modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
internal fun NotebookGallery(note: Note, onOpen: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { note.pages.size }
    LaunchedEffect(pager, note.pages.size) {
        if (note.pages.size > 1) while (true) {
            delay(2400)
            if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % pager.pageCount)
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(note.displayTitle) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingNotebook(note.coverColor, note.paperFor(0).type)
                HorizontalPager(pager, modifier = Modifier.fillMaxWidth().height(160.dp),
                    pageSpacing = 12.dp, contentPadding = PaddingValues(horizontal = 25.dp)) { index ->
                    val bitmap by produceState<ImageBitmap?>(null, note, index) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { renderNotePage(context, note, index, InkBrush(), previewPixels = 420).asImageBitmap() }
                                .getOrNull()
                        }
                    }
                    Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        bitmap?.let { Image(it, "Prévia da página ${index + 1}", Modifier.padding(5.dp)) }
                    }
                }
                Text("Página ${pager.currentPage + 1} de ${pager.pageCount}",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        },
        confirmButton = {
            TextButton(onClick = { onOpen(pager.currentPage) }) {
                Icon(painterResource(R.drawable.ic_paper_lined), null)
                Spacer(Modifier.width(6.dp))
                Text("Abrir página")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } })
}
