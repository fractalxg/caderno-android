package io.github.fractalxg.caderno

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

internal val PageSwipeEdge = 28.dp

internal fun isPageSwipeEdge(x: Float, pageWidth: Float, edgeWidth: Float): Boolean {
    if (pageWidth <= 0f || x < 0f) return false
    val local = x % pageWidth
    val edge = edgeWidth.coerceAtMost(pageWidth / 5f)
    return local <= edge || local >= pageWidth - edge
}

internal fun Modifier.edgePageSwipes(pagesPerSpread: Int): Modifier = composed {
    val gate = remember { PageSwipeGate() }
    // Remember where contact began, even after the pointer leaves the edge.
    Modifier.nestedScroll(gate).pointerInput(pagesPerSpread) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            gate.allowed = down.type == PointerType.Touch &&
                isPageSwipeEdge(down.position.x, size.width / pagesPerSpread.toFloat(), PageSwipeEdge.toPx())
        }
    }
}

private class PageSwipeGate : NestedScrollConnection {
    var allowed = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (!allowed && source == NestedScrollSource.UserInput) Offset(available.x, 0f) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (!allowed) Velocity(available.x, 0f) else Velocity.Zero
}
