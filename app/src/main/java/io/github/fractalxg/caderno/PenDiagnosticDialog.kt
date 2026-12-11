package io.github.fractalxg.caderno

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PenDiagnosticDialog(onDismiss: () -> Unit) {
    var result by remember { mutableStateOf("À espera de um toque") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Diagnosticar caneta") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Toque no quadro com a ponta da caneta e veja como o Android a identifica.")
            Box(Modifier.fillMaxWidth().height(125.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp))
                .motionEventSpy { event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                        event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                        val index = event.actionIndex
                        val type = when (event.getToolType(index)) {
                            MotionEvent.TOOL_TYPE_STYLUS -> "Caneta"
                            MotionEvent.TOOL_TYPE_ERASER -> "Borracha da caneta"
                            MotionEvent.TOOL_TYPE_FINGER -> "Dedo"
                            MotionEvent.TOOL_TYPE_MOUSE -> "Mouse"
                            else -> "Desconhecido"
                        }
                        val source = event.source.toString(16).uppercase()
                        val writes = if (event.isPen(index)) "Escrita habilitada" else "Toque comum"
                        result = "$type · 0x$source\n$writes"
                    }
                }.pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent() }
                }, contentAlignment = Alignment.Center) {
                Text(result, modifier = Modifier.padding(12.dp))
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } })
}
