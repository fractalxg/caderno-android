package io.github.fractalxg.caderno

import androidx.compose.animation.core.*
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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
                        }, shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            bitmap?.let { Image(it, "Prévia da página ${index + 1}", Modifier.padding(5.dp)) }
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