package io.github.fractalxg.caderno

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val penRouter = PenRouter()

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean =
        penRouter.dispatch(event) { cancel -> super.dispatchTouchEvent(cancel) } || super.dispatchTouchEvent(event)

    private var updateRequest by mutableLongStateOf(0L)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.isCadernoUpdate(this)) updateRequest = System.nanoTime()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.isCadernoUpdate(this)) updateRequest = System.nanoTime()
        volumeControlStream = AudioManager.STREAM_MUSIC
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val store = NoteStore(applicationContext)
        val preferences = getSharedPreferences("appearance", MODE_PRIVATE)
        setContent {
            CompositionLocalProvider(LocalPenRouter provides penRouter) {
                var palette by remember {
                    mutableStateOf(AppPalette.entries.find { it.name == preferences.getString("palette", null) }
                        ?: AppPalette.LAVENDER)
                }
                val ambient = remember { AmbientSound(applicationContext) }
                var ambientEnabled by remember {
                    mutableStateOf(preferences.getBoolean("ambient_sound", preferences.getBoolean("palette_music", true)))
                }
                DisposableEffect(ambient) {
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        when (event) {
                            androidx.lifecycle.Lifecycle.Event.ON_RESUME -> ambient.setForeground(true)
                            androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> ambient.setForeground(false)
                            else -> Unit
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose {
                        lifecycle.removeObserver(observer)
                        ambient.close()
                    }
                }
                var ambientTrack by remember {
                    mutableStateOf(AmbientTrack.entries.firstOrNull { it.name == preferences.getString("ambient_track", null) }
                        ?: AmbientTrack.SEA)
                }
                LaunchedEffect(ambientTrack, ambientEnabled) { ambient.select(ambientTrack.takeIf { ambientEnabled }) }
                var paletteOpen by rememberSaveable { mutableStateOf(false) }
                var pageSoundEnabled by remember { mutableStateOf(preferences.getBoolean("page_sound", true)) }
                val pageSound = remember { PageTurnSound(applicationContext) }
                val eraserSound = remember { EraserMotionSound(applicationContext) }
                var eraserSoundEnabled by remember { mutableStateOf(preferences.getBoolean("eraser_sound", true)) }
                DisposableEffect(pageSound, eraserSound) {
                    onDispose {
                        pageSound.close()
                        eraserSound.close()
                    }
                }
                SideEffect {
                    val barsController = WindowCompat.getInsetsController(window, window.decorView)
                    barsController.isAppearanceLightStatusBars = !palette.isDark
                    barsController.isAppearanceLightNavigationBars = !palette.isDark
                }
                var colors by remember {
                    mutableStateOf(BrushKind.entries.map { preferences.getInt("ink_" + it.name, it.defaultColor) })
                }
                var markerIntensity by remember { mutableFloatStateOf(preferences.getFloat("marker_intensity", 0.37f)) }
                var pageCurlEnabled by remember { mutableStateOf(preferences.getBoolean("page_curl", true)) }
                val scheme = remember(palette) { palette.colors() }
                MaterialTheme(colorScheme = scheme) {
                    val updates = rememberCadernoUpdates(updateRequest)
                    Surface(Modifier.fillMaxSize(), color = scheme.background) {
                        Notebook(store, { paletteOpen = true }, colors, updates, pageCurlEnabled, markerIntensity, { intensity ->
                            markerIntensity = intensity
                            preferences.edit().putFloat("marker_intensity", intensity).apply()
                        },
                            if (pageSoundEnabled) pageSound else null,
                            if (eraserSoundEnabled) eraserSound else null) { brush, color ->
                            colors = colors.toMutableList().apply { set(brush.ordinal, color) }
                            preferences.edit().putInt("ink_" + brush.name, color).apply()
                        }
                    }
                    if (paletteOpen) {
                        AppearanceDialog(palette, onSelect = {
                            palette = it
                            preferences.edit().putString("palette", it.name).apply()
                        }, ambientEnabled = ambientEnabled, onAmbientChange = {
                            ambientEnabled = it
                            preferences.edit().putBoolean("ambient_sound", it).apply()
                        }, ambientTrack = ambientTrack, onAmbientTrackChange = {
                            ambientTrack = it
                            preferences.edit().putString("ambient_track", it.name).apply()
                        }, soundEnabled = pageSoundEnabled, onSoundChange = {
                            pageSoundEnabled = it
                            if (!it) pageSound.stop()
                            preferences.edit().putBoolean("page_sound", it).apply()
                        }, eraserSoundEnabled = eraserSoundEnabled,
                        onEraserSoundChange = {
                            eraserSoundEnabled = it
                            if (!it) eraserSound.stop()
                            preferences.edit().putBoolean("eraser_sound", it).apply()
                        }, pageCurlEnabled = pageCurlEnabled, onPageCurlChange = {
                            pageCurlEnabled = it
                            preferences.edit().putBoolean("page_curl", it).apply()
                        }, onUpdates = { paletteOpen = false; updates.check() }, onDismiss = { paletteOpen = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun Notebook(
    store: NoteStore, onAppearance: () -> Unit, colors: List<Int>, updates: UpdateControls, pageCurlEnabled: Boolean, markerIntensity: Float,
    onIntensityChange: (Float) -> Unit, pageSound: PageTurnSound?,
    eraserSound: EraserMotionSound?, onColor: (BrushKind, Int) -> Unit
) {
    val notes = remember(store) { mutableStateListOf<Note>().apply { addAll(store.load()) } }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var galleryId by rememberSaveable { mutableStateOf<String?>(null) }
    var initialPage by rememberSaveable { mutableIntStateOf(0) }
    val themeCover = MaterialTheme.colorScheme.primary.toArgb()
    var coverDraft by rememberSaveable { mutableIntStateOf(themeCover) }
    var importOnOpen by rememberSaveable { mutableStateOf(false) }
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameId by rememberSaveable { mutableStateOf<String?>(null) }
    var exportId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFormat by rememberSaveable { mutableStateOf<String?>(null) }
    var copying by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val destination = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val chosen = notes.find { it.id == pendingExport }
        val format = NoteExportFormat.entries.find { it.name == pendingFormat }
        val uri = result.data?.data
        pendingExport = null
        pendingFormat = null
        if (result.resultCode == Activity.RESULT_OK && chosen != null && format != null && uri != null) {
            exporting = true
            scope.launch {
                val message = try {
                    exportNote(context, chosen, format, uri)
                    "Nota exportada."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    "Não foi possível exportar a nota."
                } finally {
                    exporting = false
                }
                messages.showSnackbar(message)
            }
        }
    }
    val note = notes.find { it.id == selected && it.trashedAt == 0L }
    BackHandler(note != null) { selected = null }

    fun save(value: Note) {
        val updated = value.copy(updated = System.currentTimeMillis())
        val index = notes.indexOfFirst { it.id == updated.id }
        if (index >= 0) notes[index] = updated else notes.add(updated)
        store.save(updated)
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        val content = Modifier.widthIn(max = 680.dp).fillMaxWidth()
        if (note == null) {
            val active = notes.filter { it.trashedAt == 0L }
                .sortedWith(compareByDescending<Note> { it.bookmarked }.thenByDescending { it.updated })
            Library(active, content, updates = updates, hasTrash = notes.any { it.trashedAt != 0L || it.deletedPages.isNotEmpty() },
                onOpen = { initialPage = 0; selected = it.id }, onPreview = { galleryId = it.id },
                onBookmark = { target ->
                    val pinned = target.copy(bookmarked = !target.bookmarked)
                    notes[notes.indexOf(target)] = pinned
                    store.save(pinned)
                }, onTrash = { trashOpen = true },
                onAppearance = onAppearance, busy = copying || exporting || pendingExport != null,
                onExport = { exportId = it.id }, onDelete = { deleteId = it.id }, onRename = { renameId = it.id },
                onCopy = { original ->
                    copying = true
                    scope.launch {
                        val message = try {
                            notes.add(store.duplicate(original))
                            "Cópia criada."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            "Não foi possível copiar a nota."
                        } finally {
                            copying = false
                        }
                        messages.showSnackbar(message)
                    }
                }) {
                coverDraft = themeCover
                creating = true
            }
        } else {
            key(note.id) {
                val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                val editor = if (landscape) Modifier.fillMaxWidth() else Modifier.widthIn(max = 840.dp).fillMaxWidth()
                NoteEditor(note, editor, landscape = landscape, initialPage = initialPage, update = { change ->
                    notes.find { it.id == note.id }?.let { current ->
                        val changed = change(current)
                        if (changed !== current) save(changed)
                    }
                }, onAppearance = onAppearance, colors = colors, onColor = onColor, pageSound = pageSound,
                    markerIntensity = markerIntensity, onIntensityChange = onIntensityChange, pageCurlEnabled = pageCurlEnabled,
                    eraserSound = eraserSound, openSourcesInitially = importOnOpen,
                    onInitialSourceHandled = { importOnOpen = false },
                    back = { selected = null }, delete = {
                    save(note.copy(trashedAt = System.currentTimeMillis()))
                    selected = null
                })
            }
        }
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
    }
    notes.find { it.id == deleteId }?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Excluir nota?") },
            text = { Text("“${target.displayTitle}” será movida para a lixeira.") },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancelar") } },
            confirmButton = {
                TextButton(onClick = {
                    save(target.copy(trashedAt = System.currentTimeMillis()))
                    deleteId = null
                }) { Text("Excluir") }
            }
        )
    }
    notes.find { it.id == renameId && it.trashedAt == 0L }?.let { target ->
        var title by rememberSaveable(target.id) { mutableStateOf(target.title) }
        fun rename() {
            val edited = title.trim()
            if (edited != target.title) save(target.copy(title = edited))
            renameId = null
        }
        AlertDialog(
            onDismissRequest = { renameId = null },
            title = { Text("Editar título") },
            text = {
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Título da nota") }
                )
            },
            confirmButton = { TextButton(onClick = ::rename) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { renameId = null }) { Text("Cancelar") } }
        )
    }
    notes.find { it.id == exportId }?.let { target ->
        AlertDialog(
            onDismissRequest = { exportId = null },
            title = { Text("Exportar nota") },
            text = {
                Column {
                    for (format in NoteExportFormat.entries) {
                        val extension = format.outputExtension(target.pages.size)
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                exportId = null
                                pendingExport = target.id
                                pendingFormat = format.name
                                val stem = target.displayTitle.map { character ->
                                    if (character in "/\\:*?\"<>|" || character.isISOControl()) '_' else character
                                }.joinToString("").trim().trim('.').take(100).ifBlank { "Nota" }
                                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = format.outputMime(target.pages.size)
                                    putExtra(Intent.EXTRA_TITLE, "$stem.$extension")
                                }
                                try {
                                    destination.launch(intent)
                                } catch (_: android.content.ActivityNotFoundException) {
                                    pendingExport = null
                                    pendingFormat = null
                                    scope.launch { messages.showSnackbar("Nenhum seletor de arquivos disponível.") }
                                }
                            }
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                val icon = if (format == NoteExportFormat.PDF) R.drawable.ic_source_file
                                    else R.drawable.ic_source_image
                                Icon(painterResource(icon), contentDescription = null)
                                Text(if (extension == "zip") "${format.title} · imagens em ZIP" else format.title)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { exportId = null }) { Text("Cancelar") } }
        )
    }
    if (trashOpen) {
        val entries = notes.flatMap { note ->
            if (note.trashedAt != 0L) listOf(TrashItem(note)) else note.deletedPages.map { TrashItem(note, it) }
        }.sortedByDescending(TrashItem::deletedAt)
        TrashDialog(entries, onRestore = { item ->
            val original = notes.find { it.id == item.note.id }
            if (original != null) save(item.page?.let { original.restorePage(it.id) } ?: original.copy(trashedAt = 0L))
        }, onEmpty = {
            notes.toList().forEach { note ->
                if (note.trashedAt != 0L) {
                    store.delete(note.id)
                    notes.remove(note)
                } else if (note.deletedPages.isNotEmpty()) save(note.copy(deletedPages = emptyList()))
            }
        }, onDismiss = { trashOpen = false })
    }
    notes.find { it.id == galleryId && it.trashedAt == 0L }?.let { source ->
        NotebookGallery(source, onOpen = { page ->
            galleryId = null
            initialPage = page
            selected = source.id
        }, onDismiss = { galleryId = null })
    }
    if (creating) {
        fun create(type: PaperType, spacing: PaperSpacing, addSource: Boolean) {
            val fresh = Note(paperType = type, paperSpacing = spacing, coverColor = coverDraft)
            initialPage = 0
            save(fresh)
            importOnOpen = addSource
            selected = fresh.id
            creating = false
        }
        PaperDialog(selected = null, onApply = { type, spacing -> create(type, spacing, false) },
            onDismiss = { creating = false },
            onAddSource = { type, spacing -> create(type, spacing, true) },
            coverPreview = { paper -> CoverPicker(coverDraft, paper) { coverDraft = it } })
    }
}

@Composable
private fun Library(
    notes: List<Note>, modifier: Modifier, updates: UpdateControls, hasTrash: Boolean, onOpen: (Note) -> Unit, onPreview: (Note) -> Unit, onAppearance: () -> Unit,
    busy: Boolean, onExport: (Note) -> Unit, onDelete: (Note) -> Unit, onCopy: (Note) -> Unit,
    onRename: (Note) -> Unit, onBookmark: (Note) -> Unit, onTrash: () -> Unit, onNew: () -> Unit
) {
    Box(modifier.fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Caderno", Modifier.weight(1f), style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
            SettingsButton(onAppearance)
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(top = 62.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 78.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 50.dp, bottomEnd = 24.dp, bottomStart = 14.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Anotações à mão", style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = onNew) { Text("Nova nota") }
                    }
                }
            }
            if (notes.isEmpty()) {
                item { Text("Crie uma nota para começar a escrever.", Modifier.padding(8.dp)) }
            }
            items(notes, key = Note::id) { note ->
                val label = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(note.updated))
                Card(onClick = { onOpen(note) }, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    var menuOpen by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).heightIn(min = 76.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconToggleButton(checked = note.bookmarked, enabled = !busy, onCheckedChange = { onBookmark(note) }) {
                            Icon(painterResource(if (note.bookmarked) R.drawable.ic_pinned_note else R.drawable.ic_bookmark_note),
                                contentDescription = if (note.bookmarked) "Desafixar nota" else "Fixar nota",
                                tint = if (note.bookmarked) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                        }
                        Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(note.displayTitle, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                        Column(Modifier.widthIn(min = 56.dp).clickable(enabled = !busy) { onPreview(note) }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val paper = note.paperFor(0).type
                            Icon(painterResource(paper.icon), contentDescription = "Prévia do caderno",
                                tint = MaterialTheme.colorScheme.primary)
                            val filled = note.filledPageCount
                            Text(if (filled == 1) "1 página" else "$filled páginas",
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Box {
                            IconButton(enabled = !busy, onClick = { menuOpen = true }) {
                                Icon(painterResource(R.drawable.ic_note_menu), contentDescription = "Opções da nota")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Editar título") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_pencil), null) },
                                    onClick = { menuOpen = false; onRename(note) })
                                DropdownMenuItem(text = { Text("Exportar") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_export_note), null) },
                                    onClick = { menuOpen = false; onExport(note) })
                                DropdownMenuItem(text = { Text("Fazer uma cópia") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_copy_note), null) },
                                    onClick = { menuOpen = false; onCopy(note) })
                                DropdownMenuItem(text = { Text("Excluir") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_delete_note), null) },
                                    onClick = { menuOpen = false; onDelete(note) })
                            }
                        }
                    }
                }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            if (updates.available == null) {
                Text("Versão ${updates.version}", Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.labelMedium)
            } else {
                TextButton(onClick = updates.install) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Versão ${updates.version}", style = MaterialTheme.typography.labelSmall)
                        Text("Atualização ${updates.available} disponível")
                    }
                }
            }
        }
        if (hasTrash) {
            FloatingActionButton(onClick = onTrash, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                Icon(painterResource(R.drawable.ic_delete_note), contentDescription = "Abrir lixeira")
            }
        }
    }
}

@Composable
private fun PageTurnButton(label: String, enabled: Boolean, onTurn: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val turn by rememberUpdatedState(onTurn)
    val longPress = LocalViewConfiguration.current.longPressTimeoutMillis
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled) {
            delay(longPress)
            while (true) {
                turn()
                delay(920L)
            }
        }
    }
    Box(Modifier
        .clip(RoundedCornerShape(24.dp))
        .combinedClickable(enabled = enabled, role = Role.Button, interactionSource = interactions,
            indication = androidx.compose.material3.ripple(), onLongClick = {}, onClick = onTurn)
        .heightIn(min = 48.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NoteEditor(
    note: Note, modifier: Modifier, landscape: Boolean, initialPage: Int, update: ((Note) -> Note) -> Unit, onAppearance: () -> Unit,
    colors: List<Int>, onColor: (BrushKind, Int) -> Unit, pageSound: PageTurnSound?, eraserSound: EraserMotionSound?,
    markerIntensity: Float, onIntensityChange: (Float) -> Unit, pageCurlEnabled: Boolean,
    openSourcesInitially: Boolean, onInitialSourceHandled: () -> Unit, back: () -> Unit, delete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var eraseMode by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf(BrushKind.PEN) }
    var widths by rememberSaveable { mutableStateOf(BrushKind.entries.map { it.defaultWidth }.toFloatArray()) }
    var thicknessOpen by remember { mutableStateOf(false) }
    var colorOpen by rememberSaveable { mutableStateOf(false) }
    val inkColor = colors[kind.ordinal]
    val beforeErasure = remember { mutableStateMapOf<Int, List<PenStroke>>() }
    val brushWidth = widths[kind.ordinal]
    var deleting by rememberSaveable { mutableStateOf(false) }
    var paperOpen by rememberSaveable { mutableStateOf(false) }
    var deletePagesOpen by rememberSaveable { mutableStateOf(false) }
    var sourcesOpen by rememberSaveable { mutableStateOf(openSourcesInitially) }
    LaunchedEffect(Unit) { if (openSourcesInitially) onInitialSourceHandled() }
    val excerpts = rememberHighlightExcerpts(note).orEmpty()
    var highlightsOpen by rememberSaveable { mutableStateOf(false) }
    var focusedHighlight by remember { mutableStateOf<HighlightExcerpt?>(null) }
    var paperSize by remember { mutableStateOf(IntSize.Zero) }
    val bringPaperIntoView = remember { BringIntoViewRequester() }
    val screenDensity = LocalDensity.current.density
    val perSpread = if (landscape) 2 else 1
    var selectedPage by rememberSaveable { mutableIntStateOf(0) }
    val pageCount = editorPageCount(note.pages.size, perSpread)
    val turnScope = key(perSpread) { rememberCoroutineScope() }
    val pager = key(perSpread) {
        rememberPagerState(initialPage = selectedPage.coerceIn(0, pageCount - 1) / perSpread) { pageCount / perSpread }
    }
    val firstVisible = (pager.settledPage * perSpread).coerceAtMost(pageCount - 1)
    val activePage = selectedPage.coerceIn(firstVisible, minOf(firstVisible + perSpread - 1, pageCount - 1))
    LaunchedEffect(firstVisible, activePage) {
        selectedPage = activePage
    }
    val touch = remember { PageCurlTouch() }
    var scriptedCurl by remember(perSpread) { mutableStateOf<ScriptedCurl?>(null) }
    var navigating by remember(perSpread) { mutableStateOf(false) }
    var navigationOpen by rememberSaveable { mutableStateOf(false) }

    fun goToPage(page: Int, excerpt: HighlightExcerpt? = null) {
        if (navigating || pager.isScrollInProgress) return
        val target = page.coerceIn(0, pageCount - 1)
        val start = pager.settledPage
        val end = target / perSpread
        val duration = 1200
        navigating = true
        focusedHighlight = null
        turnScope.launch {
            var rifflePlaying = false
            try {
                if (start != end && pageCurlEnabled && paperSize.width > 0 && paperSize.height > 0) {
                    val distance = kotlin.math.abs(end - start)
                    // Sample long jumps so the animation has a bounded number of full-size page textures.
                    val steps = distance.coerceAtMost(6)
                    val route = (0..steps).map { step ->
                        (start + (end.toLong() - start) * step / steps).toInt()
                    }
                    val pages = renderCurlPages(context, note, route, paperSize, screenDensity, perSpread)
                    if (route.all(pages::containsKey)) {
                        val progress = Animatable(0f)
                        scriptedCurl = ScriptedCurl(start, end, pages, progress.asState(), route)
                        withFrameNanos { }
                        pageSound?.riffle(duration)
                        rifflePlaying = true
                        progress.animateTo(1f, tween(durationMillis = duration, easing = LinearEasing))
                        pageSound?.stop()
                        rifflePlaying = false
                    }
                }
                pager.scrollToPage(end)
                selectedPage = target
                withFrameNanos { }
                scriptedCurl = null
                if (excerpt != null && paperSize.width > 0 && paperSize.height > 0) {
                    val width = paperSize.width.toFloat() / perSpread
                    val offset = (target % perSpread) * width
                    val b = excerpt.bounds(width, paperSize.height.toFloat(), screenDensity)
                    bringPaperIntoView.bringIntoView(Rect(b.left + offset, b.top, b.right + offset, b.bottom))
                    focusedHighlight = excerpt
                }
            } finally {
                if (rifflePlaying) pageSound?.stop()
                scriptedCurl = null
                navigating = false
            }
        }
    }

    var openedGalleryPage by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialPage, perSpread) {
        if (initialPage > 0 && !openedGalleryPage) {
            snapshotFlow { paperSize }.first { it.width > 0 && it.height > 0 }
            openedGalleryPage = true
            goToPage(initialPage)
        }
    }

    fun turn(direction: Int) {
        val start = pager.settledPage
        val end = (start + direction).coerceIn(0, pager.pageCount - 1)
        if (navigating || pager.isScrollInProgress || start == end) return
        navigating = true
        turnScope.launch {
            try {
                if (pageCurlEnabled && paperSize.width > 0 && paperSize.height > 0) {
                    val pages = renderCurlPages(context, note, listOf(start, end), paperSize, screenDensity, perSpread)
                    if (pages.containsKey(start) && pages.containsKey(end)) {
                        val progress = Animatable(0f)
                        scriptedCurl = ScriptedCurl(start, end, pages, progress.asState())
                        val duration = if (perSpread == 2) 640 else 430
                        pageSound?.riffle(duration)
                        progress.animateTo(1f, tween(durationMillis = duration, easing = LinearEasing))
                    }
                }
                pager.scrollToPage(end)
                selectedPage = end * perSpread
                if (scriptedCurl == null) pageSound?.riffle(430)
                withFrameNanos { }
            } finally {
                scriptedCurl = null
                navigating = false
            }
        }
    }

    var layoutPage by rememberSaveable { mutableIntStateOf(0) }
    var stagedSources by rememberSaveable { mutableStateOf<List<PageSource>?>(null) }
    var stylusDown by remember(perSpread) { mutableStateOf(false) }
    val currentPaper = note.paperFor(activePage)
    val pageAspect = PaperAspectRatio * perSpread
    DisposableEffect(eraserSound) { onDispose { eraserSound?.stop() } }
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pager, pageSound) {
        if (pageSound == null) return@LaunchedEffect
        val motion = PageTurnMotion(pager.settledPage)
        try {
            snapshotFlow {
                TurnPosition(pager.currentPage, pager.currentPageOffsetFraction,
                    pager.isScrollInProgress, pager.settledPage, dragging, navigating)
            }.collect { frame ->
                val update = motion.update(frame.page, frame.offset, frame.scrolling, frame.settledPage, frame.dragging)
                if (frame.programmatic) return@collect
                when (update) {
                    is PageTurnMotion.Update.Motion -> pageSound.move(update.progress, update.restart)
                    PageTurnMotion.Update.Retreat -> pageSound.pauseDrag()
                    PageTurnMotion.Update.Complete -> pageSound.stop()
                    PageTurnMotion.Update.Cancel -> pageSound.stop()
                    null -> Unit
                }
            }
        } finally {
            pageSound.stop()
        }
    }
    Column(modifier.fillMaxHeight().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹  Notas") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { paperOpen = true }) {
                    Icon(painterResource(currentPaper.type.icon), contentDescription = "Tipo de papel da página")
                }
                IconButton(onClick = { sourcesOpen = true }) {
                    Icon(painterResource(R.drawable.ic_add_source), contentDescription = "Adicionar fonte")
                }
                SettingsButton(onAppearance)
                TextButton(onClick = { deleting = true }) { Text("Excluir") }
            }
        }
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = note.title, onValueChange = { value -> update { it.copy(title = value) } },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Título") }, shape = RoundedCornerShape(18.dp)
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (option in BrushKind.entries) {
                    FilledTonalIconToggleButton(
                        checked = !eraseMode && kind == option,
                        onCheckedChange = { kind = option; eraseMode = false },
                        colors = toolColors()
                    ) {
                        Icon(painterResource(option.icon), contentDescription = option.title)
                    }
                }
                Box {
                    IconButton(onClick = { thicknessOpen = true }) {
                        Icon(painterResource(R.drawable.ic_tip_width), contentDescription = "Espessura da ponta")
                    }
                    DropdownMenu(expanded = thicknessOpen, onDismissRequest = { thicknessOpen = false }) {
                        Column(Modifier.width(240.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text("Espessura · " + kind.title, style = MaterialTheme.typography.titleSmall)
                            BrushPreview(kind, brushWidth, inkColor, markerIntensity)
                            Slider(
                                value = brushWidth,
                                onValueChange = { value ->
                                    widths = widths.copyOf().also { it[kind.ordinal] = value }
                                },
                                valueRange = kind.widths,
                                modifier = Modifier.fillMaxWidth().semantics {
                                    contentDescription = "Espessura da ponta"
                                }
                            )
                            if (kind == BrushKind.HIGHLIGHTER) {
                                Text("Intensidade · ${(markerIntensity * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
                                Slider(markerIntensity, onIntensityChange, valueRange = 0.12f..0.70f,
                                    modifier = Modifier.semantics { contentDescription = "Intensidade do marca-texto" })
                            }
                        }
                    }
                }
                FilledTonalIconToggleButton(
                    checked = eraseMode,
                    onCheckedChange = { eraseMode = it },
                    colors = toolColors()
                ) {
                    Icon(painterResource(R.drawable.ic_eraser), contentDescription = "Borracha")
                }
                IconButton(
                    enabled = !pager.isScrollInProgress &&
                        (activePage in beforeErasure ||
                            note.pages.getOrNull(activePage)?.isNotEmpty() == true),
                    onClick = {
                        val index = activePage

                        val restored = beforeErasure.remove(index)
                        update { current ->
                            val page = current.pages.getOrNull(index).orEmpty()
                            current.withPage(index, restored ?: page.dropLast(1))
                        }
                    }
                ) {
                    Icon(painterResource(R.drawable.ic_undo), contentDescription = "Desfazer")
                }
                if (excerpts.isNotEmpty()) TextButton(onClick = { highlightsOpen = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(painterResource(R.drawable.ic_find_highlight), contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Pesquisar trecho grifado", maxLines = 1)
                }
            }
            ActiveTool(kind, eraseMode, inkColor, note.sources[activePage]?.displayTitle) {
                colorOpen = true
            }
            val cover = Color(note.coverColor)
            val sheet = Modifier.fillMaxWidth().aspectRatio(pageAspect).clip(RoundedCornerShape(20.dp))
                .background(cover).padding(horizontal = 5.dp, vertical = 4.dp).clipToBounds()
                .bringIntoViewRequester(bringPaperIntoView).onSizeChanged { paperSize = it }
                .pageSoundOnTouch(pager, pageSound)
            Box(if (pageCurlEnabled) sheet.observeCurlTouch(touch) else sheet) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.matchParentSize(),
                    userScrollEnabled = !navigating && !stylusDown,
                    flingBehavior = if (landscape && pageCurlEnabled) {
                        PagerDefaults.flingBehavior(
                            state = pager,
                            decayAnimationSpec = exponentialDecay(frictionMultiplier = 4f),
                            snapAnimationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
                            snapPositionalThreshold = 0.48f
                        )
                    } else {
                        PagerDefaults.flingBehavior(
                            state = pager,
                            snapAnimationSpec = spring(dampingRatio = 1f, stiffness = 380f),
                            snapPositionalThreshold = 0.48f
                        )
                    },
                    overscrollEffect = if (landscape) null else androidx.compose.foundation.rememberOverscrollEffect(),
                    pageSpacing = 12.dp,
                    beyondViewportPageCount = 1
                ) { spread ->
                    Row(Modifier.fillMaxSize().graphicsLayer {
                        if (pageCurlEnabled) {
                            val displacement = pager.currentPage - spread + pager.currentPageOffsetFraction
                            translationX = displacement * (size.width + 12.dp.toPx())
                            alpha = if (spread == pager.settledPage) 1f else 0f
                        }
                    }) {
                        for (slot in 0 until perSpread) {
                            val index = spread * perSpread + slot
                            val pagePaper = note.paperFor(index)
                            Paper(
                                paperType = pagePaper.type,
                                noteId = note.id,
                                source = note.sources[index],
                                onStylusContact = { stylusDown = it },
                                spacing = pagePaper.spacing.forType(pagePaper.type),
                                strokes = note.pages.getOrNull(index).orEmpty(),
                                weight = brushWidth,
                                kind = kind,
                                inkColor = inkColor,
                                highlighterIntensity = markerIntensity,
                                focusedHighlight = focusedHighlight?.takeIf { it.page == index },
                                eraserSelected = eraseMode,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                enabled = !navigating && spread == pager.settledPage,
                                onActivate = { selectedPage = index },
                                onStroke = { stroke ->
                                    beforeErasure.remove(index)
                                    update { current ->
                                        current.withPage(index, current.pages.getOrNull(index).orEmpty() + stroke)
                                    }
                                },
                                onErase = { points, radius, dpInPaper ->

                                    val page = note.pages.getOrNull(index).orEmpty()
                                    val remaining = rubStrokes(page, points, radius, dpInPaper)
                                    if (remaining !== page) {
                                        beforeErasure[index] = page
                                        update { it.withPage(index, remaining) }
                                    }
                                },
                                onRubMotion = { dx, dy, time -> eraserSound?.motion(dx, dy, time) },
                                onRubEnd = { eraserSound?.stop() }
                            )
                        }
                    }
                }
                if (landscape) {
                    Box(Modifier.align(Alignment.Center).fillMaxHeight().width(14.dp).background(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f), Color.Transparent))))
                }
                if (pageCurlEnabled) {
                    PageCurlOverlay(note, pager, paperSize, screenDensity, touch, scriptedCurl, perSpread, Modifier.matchParentSize())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                PageTurnButton("Anterior", enabled = pager.currentPage > 0) { turn(-1) }
                TextButton(enabled = !navigating && !pager.isScrollInProgress, onClick = { navigationOpen = true }) {
                    val first = pager.currentPage * perSpread + 1
                    val last = (first + perSpread - 1).coerceAtMost(pageCount)
                    val label = if (first == last) "Página $first" else "Páginas $first–$last"
                    Text("$label / ${pageCount}", style = MaterialTheme.typography.labelLarge)
                }
                PageTurnButton("Próxima", enabled = pager.currentPage + 1 < pager.pageCount) { turn(1) }
            }
            if (landscape) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (index in firstVisible..minOf(firstVisible + 1, pageCount - 1)) {
                        FilterChip(selected = activePage == index, enabled = !navigating && !pager.isScrollInProgress,
                            onClick = { selectedPage = index }, label = { Text("Página ${index + 1}") })
                    }
                }
            }
            if (note.sources[activePage] != null) {
                TextButton(onClick = {
                    layoutPage = activePage
                    stagedSources = emptyList()
                }, enabled = !navigating && !pager.isScrollInProgress) {
                    Icon(painterResource(R.drawable.ic_add_source), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Organizar trechos")
                }
            }
            TextButton(
                onClick = { deletePagesOpen = true },
                enabled = !pager.isScrollInProgress,
                modifier = Modifier.align(Alignment.End)
            ) { Text("Excluir páginas") }
        }

    }

    if (navigationOpen) {
        PageNavigationDialog(activePage, pageCount, onApply = { page ->
            navigationOpen = false
            goToPage(page)
        }, onDismiss = { navigationOpen = false })
    }
    if (highlightsOpen && excerpts.isNotEmpty()) {
        HighlightsDialog(note, excerpts, onSelect = { excerpt ->
            highlightsOpen = false
            goToPage(excerpt.page, excerpt)
        }, onDismiss = { highlightsOpen = false })
    }
    SourceActions(note.id, sourcesOpen, onDismiss = { sourcesOpen = false }) { imported ->
        layoutPage = activePage
        stagedSources = imported.takeIf { it.isNotEmpty() }?.let { ArrayList(it) }
    }
    stagedSources?.let { incoming ->
        SourceLayoutDialog(note, layoutPage, incoming, onApply = { placements ->
            val page = layoutPage
            update { it.withSourceLayout(page, placements) }
            val kept = placements.mapTo(mutableSetOf(), PageSource::file)
            val removedImports = incoming.filterNot { it.file in kept }
            if (removedImports.isNotEmpty()) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val directory = sourceDirectory(context, note.id)
                removedImports.forEach { java.io.File(directory, it.file).delete() }
            }
            stagedSources = null
        }, onNewPages = {
            val index = note.firstSourcePage()
            update { it.withSources(incoming) }
            stagedSources = null
            scope.launch {
                snapshotFlow { pager.pageCount }.first { it > index / perSpread }
                pager.scrollToPage(index / perSpread)
                selectedPage = index
            }
        }, onDismiss = {
            stagedSources = null
            if (incoming.isNotEmpty()) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val directory = sourceDirectory(context, note.id)
                incoming.forEach { java.io.File(directory, it.file).delete() }
            }
        })
    }
    if (deletePagesOpen) {
        DeletePagesDialog(note, activePage, onDelete = { selection ->
            val oldIndex = activePage
            val total = (note.pages.size - selection.size).coerceAtLeast(1)
            val target = (oldIndex - selection.count { it < oldIndex }).coerceIn(0, total - 1)
            beforeErasure.clear()
            update { it.trashPages(selection, System.currentTimeMillis()) }
            deletePagesOpen = false
            scope.launch {
                snapshotFlow { pager.pageCount }.first { it == editorPageCount(total, perSpread) / perSpread }
                pager.scrollToPage(target / perSpread)
                selectedPage = target
            }
        }, onDismiss = { deletePagesOpen = false })
    }
    if (paperOpen) {
        PaperDialog(currentPaper.type, currentPaper.spacing, onApply = { type, spacing ->
            update { it.withPaper(activePage, PagePaper(type, spacing)) }
            paperOpen = false
        }, onDismiss = { paperOpen = false }, pageNumber = activePage + 1)
    }
    if (deleting) {
        AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Excluir nota?") },
            text = { Text("A nota será movida para a lixeira.") },
            confirmButton = { TextButton(onClick = delete) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancelar") } })
    }
    if (colorOpen && !eraseMode) {
        InkColorDialog(kind, inkColor, onApply = {
            onColor(kind, it)
            colorOpen = false
        }, onDismiss = { colorOpen = false })
    }
}

private val BrushKind.icon: Int get() = when (this) {
    BrushKind.PENCIL -> R.drawable.ic_pencil
    BrushKind.PEN -> R.drawable.ic_pen
    BrushKind.HIGHLIGHTER -> R.drawable.ic_highlighter
}

@Composable
private fun BrushPreview(kind: BrushKind, width: Float, inkColor: Int, intensity: Float) {
    val brush = remember { InkBrush() }
    val paper = Color(0xFFFAF8EF)
    Surface(shape = RoundedCornerShape(12.dp), color = paper, modifier = Modifier.padding(top = 8.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(58.dp).semantics { contentDescription = "Prévia da ponta e do traço" }
        ) {
            val scale = size.width
            val y = center.y / scale
            val tip = InkPoint(0.16f, y, 0, 0.58f)
            val sample = listOf(
                InkPoint(0.34f, y + 0.025f, 0, 0.4f),
                InkPoint(0.43f, y - 0.015f, 10, 0.5f),
                InkPoint(0.46f, y + 0.006f, 13, 0.56f),
                InkPoint(0.49f, y - 0.025f, 15, 0.6f),
                InkPoint(0.52f, y - 0.008f, 19, 0.63f),
                InkPoint(0.64f, y + 0.025f, 30, 0.8f),
                InkPoint(0.83f, y - 0.018f, 45, 0.65f)
            )
            drawIntoCanvas {
                val native = it.nativeCanvas
                val layer = if (kind == BrushKind.HIGHLIGHTER) native.saveLayer(0f, 0f, size.width, size.height, null) else -1
                brush.draw(native, listOf(tip), scale, density, width, kind, inkColor, intensity = intensity)
                brush.draw(native, sample, scale, density, width, kind, inkColor, intensity = intensity)
                if (layer != -1) native.restoreToCount(layer)
            }
        }
    }
}

@Composable
private fun ActiveTool(kind: BrushKind, erasing: Boolean, inkColor: Int, sourceTitle: String?, onPickColor: () -> Unit) {
    val name = if (erasing) "Borracha" else kind.title
    val detail = if (erasing) "Esfregue para apagar aos poucos" else when (kind) {
        BrushKind.PENCIL -> "Grafite com textura"
        BrushKind.PEN -> "Tinta sólida sensível à pressão"
        BrushKind.HIGHLIGHTER -> "Ponta chata e tinta translúcida"
    }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(if (erasing) R.drawable.ic_eraser else kind.icon), contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(sourceTitle ?: detail, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            if (!erasing) {
                OutlinedButton(onClick = onPickColor, contentPadding = PaddingValues(horizontal = 11.dp)) {
                    Box(Modifier.size(16.dp).background(Color(inkColor), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text("Cor")
                }
            }
        }
    }
}

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(R.drawable.ic_settings), contentDescription = "Configurações")
    }
}

@Composable
private fun toolColors() = IconButtonDefaults.filledTonalIconToggleButtonColors(
    checkedContainerColor = MaterialTheme.colorScheme.primary,
    checkedContentColor = MaterialTheme.colorScheme.onPrimary
)
private data class TurnPosition(
    val page: Int, val offset: Float, val scrolling: Boolean, val settledPage: Int, val dragging: Boolean,
    val programmatic: Boolean
)
private fun Modifier.pageSoundOnTouch(pager: PagerState, sound: PageTurnSound?): Modifier {
    if (sound == null) return this
    return pointerInput(pager, sound) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Touch || pager.isScrollInProgress) return@awaitEachGesture
            val originPage = pager.settledPage
            var started = false
            var vertical = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                if (finger.pressed && !started && !vertical && !pager.isScrollInProgress) {
                    val movement = finger.position - down.position
                    val x = abs(movement.x)
                    val y = abs(movement.y)
                    val hasPage = if (movement.x < 0) originPage + 1 < pager.pageCount else originPage > 0
                    if (x >= 1.dp.toPx() && x > y && hasPage) {
                        sound.move(0.012f)
                        started = true
                    } else if (y >= 3.dp.toPx() && y > x) {
                        vertical = true
                    }
                }
            } while (finger.pressed)
            if (started && !pager.isScrollInProgress && pager.settledPage == originPage) sound.stop()
        }
    }
}