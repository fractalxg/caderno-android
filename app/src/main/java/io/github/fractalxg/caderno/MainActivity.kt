package io.github.fractalxg.caderno

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val page = Color(0xFFF3F0F6)
private val violet = Color(0xFF564467)
private val dark = Color(0xFF25212B)
private val tones = lightColorScheme(
    primary = violet, onPrimary = Color.White,
    primaryContainer = Color(0xFFE1D5F0), onPrimaryContainer = Color(0xFF30253C),
    secondaryContainer = Color(0xFFE7DDF0), onSecondaryContainer = dark,
    surface = page, onSurface = dark, background = page, onBackground = dark,
    surfaceContainer = Color(0xFFEDE7F2),
    outline = Color(0xFF81768A)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val store = NoteStore(applicationContext)
        setContent {
            MaterialTheme(colorScheme = tones) {
                Surface(Modifier.fillMaxSize(), color = page) {
                    Notebook(store)
                }
            }
        }
    }
}

@Composable
private fun Notebook(store: NoteStore) {
    val notes = remember(store) { mutableStateListOf<Note>().apply { addAll(store.load()) } }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val note = notes.find { it.id == selected }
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
            Library(notes.sortedByDescending(Note::updated), content, onOpen = { selected = it.id }) {
                val fresh = Note()
                save(fresh)
                selected = fresh.id
            }
        } else {
            key(note.id) {
                NoteEditor(note, content, save = ::save, back = { selected = null }, delete = {
                    store.delete(note.id)
                    notes.removeAll { it.id == note.id }
                    selected = null
                })
            }
        }
    }
}

@Composable
private fun Library(notes: List<Note>, modifier: Modifier, onOpen: (Note) -> Unit, onNew: () -> Unit) {
    LazyColumn(
        modifier.fillMaxHeight(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = tones.primaryContainer,
                contentColor = tones.onPrimaryContainer,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 50.dp, bottomEnd = 24.dp, bottomStart = 14.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Caderno", style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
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
            Card(onClick = { onOpen(note) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFCFAFE))) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(note.displayTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (note.transcript.isNotBlank()) {
                        Text(note.transcript, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteEditor(
    note: Note, modifier: Modifier, save: (Note) -> Unit, back: () -> Unit, delete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val latestNote by rememberUpdatedState(note)
    var client by remember { mutableStateOf<Handwriting?>(null) }
    var transcriptOpen by rememberSaveable { mutableStateOf(false) }
    var penOnly by rememberSaveable { mutableStateOf(false) }
    var thick by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var replacing by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { client?.close() } }

    fun recognize() {
        val strokes = note.ink
        if (busy || strokes.isEmpty()) return
        busy = true
        scope.launch {
            var downloading = false
            try {
                status = "Preparando reconhecimento…"
                val handwriting = client ?: Handwriting().also { client = it }
                handwriting.prepare {
                    downloading = true
                    status = "Baixando o modelo de português…"
                }
                downloading = false
                status = "Reconhecendo a escrita…"
                val result = handwriting.recognize(strokes)
                if (result.isNullOrBlank()) {
                    status = "Nenhum texto foi encontrado nos traços."
                } else {
                    save(latestNote.copy(transcript = result))
                    transcriptOpen = true
                    status = "Texto reconhecido. Toque no campo para editar."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.w("Caderno", "Reconhecimento indisponível", failure)
                status = if (downloading) "O download falhou. Verifique a conexão e tente de novo."
                    else "O reconhecimento falhou. Tente de novo."
            } finally {
                busy = false
            }
        }
    }

    Column(modifier.fillMaxHeight().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹  Notas") }
            TextButton(onClick = { deleting = true }, enabled = !busy) { Text("Excluir") }
        }
        val scroll = rememberScrollState()
        LaunchedEffect(transcriptOpen) { scroll.scrollTo(0) }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = note.title, onValueChange = { save(note.copy(title = it)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Título") }, shape = RoundedCornerShape(18.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !transcriptOpen, onClick = { transcriptOpen = false },
                    label = { Text("Escrita") })
                FilterChip(selected = transcriptOpen, onClick = { transcriptOpen = true },
                    label = { Text("Texto") })
            }
            if (transcriptOpen) {
                OutlinedTextField(value = note.transcript, onValueChange = { save(note.copy(transcript = it)) },
                    modifier = Modifier.fillMaxWidth(), minLines = 6, enabled = !busy,
                    label = { Text("Texto da nota") }, shape = RoundedCornerShape(18.dp))
                FilledTonalButton(enabled = note.transcript.isNotBlank(), onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(note.displayTitle, note.transcript))
                    status = "Texto copiado."
                }) { Text("Copiar texto") }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = penOnly, onClick = { penOnly = !penOnly },
                        label = { Text("Só caneta") })
                    FilterChip(selected = thick, onClick = { thick = !thick },
                        label = { Text("Traço grosso") })
                    TextButton(enabled = note.ink.isNotEmpty() && !busy,
                        onClick = { save(note.copy(ink = note.ink.dropLast(1))) }) { Text("Desfazer") }
                }
                Paper(note.ink, if (thick) 4.8f else 2.6f, penOnly, onStroke = { stroke ->
                    if (!busy) save(latestNote.copy(ink = latestNote.ink + stroke))
                }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (status.isNotEmpty()) {
            Text(status, Modifier.padding(vertical = 5.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall)
        }
        Button(onClick = {
            if (note.transcript.isBlank()) recognize() else replacing = true
        }, enabled = note.ink.isNotEmpty() && !busy, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(if (busy) "Em andamento…" else "Converter em texto")
        }
    }

    if (deleting) {
        AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Excluir nota?") },
            text = { Text("A escrita e o texto desta nota serão apagados.") },
            confirmButton = { TextButton(onClick = delete) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancelar") } })
    }
    if (replacing) {
        AlertDialog(onDismissRequest = { replacing = false }, title = { Text("Substituir o texto?") },
            text = { Text("A conversão usará todos os traços da nota e substituirá o texto atual.") },
            confirmButton = { TextButton(onClick = { replacing = false; recognize() }) { Text("Converter") } },
            dismissButton = { TextButton(onClick = { replacing = false }) { Text("Cancelar") } })
    }
}
