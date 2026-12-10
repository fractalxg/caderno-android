package io.github.fractalxg.caderno

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.withContext

private val legacyCoverColors = AppPalette.entries.zip(listOf(
        0xFF593782, 0xFF15264F, 0xFF32634F, 0xFF4B5059, 0xFFA7412D,
        0xFF156C91, 0xFF79842C, 0xFFB43876, 0xFF167978, 0xFFC58132,
        0xFF6A84DA, 0xFFAA79DA, 0xFFFF623D, 0xFFF0EEE4, 0xFFD7B565,
        0xFFA7D860, 0xFFF496C4, 0xFF7CC4F7, 0xFF823C39, 0xFF86E3CF
    )).associate { (palette, swatch) -> palette to swatch.toInt() }

internal fun findCoverFinish(color: Int): Pair<AppPalette, CoverFinish>? {
    for (palette in AppPalette.entries) {
        val finish = CoverFinish.entries.firstOrNull { it.color(palette).toArgb() == color }
        if (finish != null) return palette to finish
    }
    return legacyCoverColors.entries.firstOrNull { it.value == color }?.key?.let { it to CoverFinish.ACCENT }
}

@Composable
internal fun CoverPicker(color: Int, paper: PaperType, onColor: (Int) -> Unit) {
    val finish = findCoverFinish(color)
    var choosing by remember { mutableStateOf(false) }
    Text("Capa dura", style = MaterialTheme.typography.titleMedium)
    FloatingNotebook(color, paper)
    OutlinedButton(onClick = { choosing = !choosing }, modifier = Modifier.fillMaxWidth()) {
        Icon(painterResource(R.drawable.ic_palette), null)
        Spacer(Modifier.width(8.dp))
        val selectedTitle = finish?.let { (palette, type) -> "${palette.title} · ${type.label}" }
        Text(if (selectedTitle == null) "Trocar cor da capa" else "Capa · $selectedTitle")
    }
    if (choosing) Column(Modifier.fillMaxWidth()) {
        AppPalette.entries.forEach { palette ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(palette.title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                CoverFinish.entries.forEach { type ->
                    val swatch = type.color(palette)
                    val choice = swatch.toArgb()
                    IconToggleButton(checked = color == choice, onCheckedChange = { onColor(choice) },
                        modifier = Modifier.size(44.dp).semantics { contentDescription = "${palette.title}, ${type.label}" }) {
                        val selected = color == choice
                        val ring = MaterialTheme.colorScheme.primary
                        Box(Modifier.size(37.dp)
                            .border(if (selected) 2.dp else 1.dp,
                                if (selected) ring else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .padding(4.dp).clip(CircleShape).background(swatch), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.matchParentSize()) {
                                drawCoverPattern(palette, swatch, 0.8.dp.toPx(), type) { p ->
                                    Offset(p.x * size.width, p.y * size.height)
                                }
                            }
                            Canvas(Modifier.size(17.dp)) {
                                if (selected) {
                                    val check = Path().apply {
                                        moveTo(size.width * 0.18f, size.height * 0.52f)
                                        lineTo(size.width * 0.41f, size.height * 0.73f)
                                        lineTo(size.width * 0.84f, size.height * 0.25f)
                                    }
                                    drawPath(check, if (swatch.luminance() > 0.45f) Color.Black else Color.White,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(),
                                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                            join = androidx.compose.ui.graphics.StrokeJoin.Round))
                                }
                            }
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
    val bookWindow = selected / 8 * 8
    val bookPages by produceState<List<android.graphics.Bitmap>>(emptyList(), note, bookWindow) {
        value = withContext(Dispatchers.IO) {
            val brush = InkBrush()
            (bookWindow until minOf(note.pages.size, bookWindow + 8)).mapNotNull { index ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                runCatching { renderNotePage(context, note, index, brush, previewPixels = 308) }.getOrNull()
            }
        }
    }
    val fling = PagerDefaults.flingBehavior(pager, pagerSnapDistance = PagerSnapDistance.atMost(12))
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
                FloatingNotebook(note.coverColor, note.paperFor(0).type, pages = bookPages, pageIndex = selected - bookWindow)
                Spacer(Modifier.height(12.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val cardWidth = (maxWidth * 0.49f).coerceIn(1.dp, 126.dp)
                    HorizontalPager(pager, modifier = Modifier.fillMaxWidth().height(174.dp),
                        pageSize = PageSize.Fixed(cardWidth), pageSpacing = 12.dp,
                        flingBehavior = fling,
                        contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
                        userScrollEnabled = count > 1) { slot ->
                        val index = slot % count
                        val bitmap by produceState<ImageBitmap?>(null, note, index) {
                            value = withContext(Dispatchers.IO) {
                                runCatching { renderNotePage(context, note, index, InkBrush(), previewPixels = 420).asImageBitmap() }
                                    .getOrNull()
                            }
                        }
                        Box(Modifier.fillMaxSize()) {
                            Canvas(Modifier.matchParentSize()) {
                                val middle = Offset(size.width / 2, size.height * 0.97f)
                                val radius = size.width * 0.50f
                                scale(1f, 0.14f, pivot = middle) {
                                    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.32f), Color.Transparent),
                                        center = middle, radius = radius), radius, middle)
                                }
                            }
                            Surface(Modifier.fillMaxSize().padding(bottom = 10.dp).graphicsLayer {
                                val distance = (slot - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(-2f, 2f)
                                rotationY = -distance * 23f
                                rotationZ = distance * 2f
                                translationY = abs(distance) * 5.dp.toPx()
                                scaleX = 1f - abs(distance) * 0.08f
                                scaleY = scaleX
                                cameraDistance = 18.dp.toPx()
                            }, shape = RoundedCornerShape(3.dp), shadowElevation = 0.dp,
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
                                            Color(0x277B5129), Color(0x07B38B52),
                                            Color.Transparent, Color(0x1D896033))))
                                        val rim = 1.dp.toPx()
                                        val rounded = CornerRadius(3.dp.toPx())
                                        drawRoundRect(
                                            Brush.linearGradient(listOf(Color(0xBAFFFAE9), Color.Transparent, Color(0xA08A6E43))),
                                            topLeft = Offset(rim / 2f, rim / 2f),
                                            size = Size(size.width - rim, size.height - rim),
                                            cornerRadius = rounded, style = Stroke(rim))
                                        drawLine(Color(0x6C8C7048), Offset(rim, size.height - rim),
                                            Offset(size.width - rim, size.height - rim), rim)
                                        val corner = (size.width * 0.13f).coerceAtMost(15.dp.toPx())
                                        val onRight = index % 2 == 0
                                        val edge = if (onRight) size.width else 0f
                                        val inset = edge + if (onRight) -corner else corner
                                        val tip = Offset(edge, size.height - corner)
                                        val end = Offset(inset, size.height)
                                        val ear = Path().apply {
                                            moveTo(tip.x, tip.y)
                                            quadraticTo(edge + (inset - edge) * 0.44f, size.height - corner * 0.3f,
                                                end.x, end.y)
                                            lineTo(edge, size.height)
                                            close()
                                        }
                                        drawPath(ear, Brush.linearGradient(
                                            listOf(Color(0xFFA99572), Color(0xFFF9EED7)), tip, end))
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