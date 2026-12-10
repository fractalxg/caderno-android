package io.github.fractalxg.caderno

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.random.Random
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun CoverPicker(color: Int, paper: PaperType, onColor: (Int) -> Unit) {
    val choices = AppPalette.entries.map { it.title to it.accent.toArgb() }
    var choosing by remember { mutableStateOf(false) }
    Text("Capa dura", style = MaterialTheme.typography.titleMedium)
    FloatingNotebook(color, paper)
    OutlinedButton(onClick = { choosing = !choosing }, modifier = Modifier.fillMaxWidth()) {
        Icon(painterResource(R.drawable.ic_palette), null)
        Spacer(Modifier.width(8.dp))
        Text("Trocar cor da capa")
    }
    if (choosing) Column(Modifier.fillMaxWidth()) {
        choices.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (title, choice) ->
                    val swatch = Color(choice)
                    IconToggleButton(checked = color == choice, onCheckedChange = { onColor(choice) },
                        modifier = Modifier.size(44.dp)) {
                        Box(Modifier.size(30.dp).background(swatch, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_caderno), contentDescription = title,
                                tint = if (color != choice) Color.Transparent
                                    else if (swatch.luminance() > 0.45f) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NotebookGallery(note: Note, onOpen: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val count = note.pages.size.coerceAtLeast(1)
    val center = if (count > 1) Int.MAX_VALUE / 2 / count * count else 0
    val pager = rememberPagerState(initialPage = center) { if (count > 1) Int.MAX_VALUE else 1 }
    val selected = pager.currentPage % count
    LaunchedEffect(pager, note.pages.size) {
        if (note.pages.size > 1) while (true) {
            delay(2400)
            if (!pager.isScrollInProgress) {
                val next = if (pager.currentPage == Int.MAX_VALUE - 1) center else pager.currentPage + 1
                pager.animateScrollToPage(next, animationSpec = tween(650, easing = FastOutSlowInEasing))
            }
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(note.displayTitle) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingNotebook(note.coverColor, note.paperFor(0).type)
                Spacer(Modifier.height(12.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val cardWidth = (maxWidth * 0.49f).coerceIn(1.dp, 126.dp)
                    HorizontalPager(pager, modifier = Modifier.fillMaxWidth().height(174.dp),
                        pageSize = PageSize.Fixed(cardWidth), pageSpacing = 9.dp,
                        contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
                        userScrollEnabled = count > 1) { slot ->
                        val index = slot % count
                        val bitmap by produceState<ImageBitmap?>(null, note, index) {
                            value = withContext(Dispatchers.IO) {
                                runCatching { renderNotePage(context, note, index, InkBrush(), previewPixels = 420).asImageBitmap() }
                                    .getOrNull()
                            }
                        }
                        Surface(Modifier.fillMaxSize().graphicsLayer {
                            val distance = (slot - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(-2f, 2f)
                            rotationY = -distance * 17f
                            scaleX = 1f - abs(distance) * 0.08f
                            scaleY = scaleX
                            alpha = 1f - abs(distance) * 0.16f
                            cameraDistance = 18.dp.toPx()
                        }, shape = RoundedCornerShape(3.dp), shadowElevation = 3.dp,
                            color = note.paperFor(index).type.color) {
                            Box {
                                bitmap?.let { Image(it, "Prévia da página ${index + 1}",
                                    Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                val fibers = remember(index) {
                                    val random = Random(index + 128)
                                    List(140) { Offset(random.nextFloat(), random.nextFloat()) }
                                }
                                Canvas(Modifier.matchParentSize()) {
                                    drawRect(Brush.horizontalGradient(listOf(
                                        Color.Black.copy(alpha = 0.10f), Color.Transparent,
                                        Color.Transparent, Color.Black.copy(alpha = 0.05f))))
                                    fibers.forEachIndexed { grain, point ->
                                        drawCircle(
                                            if (grain % 2 == 0) Color(0x0C7D6344) else Color(0x19FFFFFF),
                                            0.45.dp.toPx(), Offset(point.x * size.width, point.y * size.height))
                                    }
                                }
                            }
                        }
                    }
                }
                Text("Página ${selected + 1} de $count",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        },
        confirmButton = {
            TextButton(onClick = { onOpen(selected) }) {
                Icon(painterResource(R.drawable.ic_paper_lined), null)
                Spacer(Modifier.width(6.dp))
                Text("Abrir página")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } })
}