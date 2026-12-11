package io.github.fractalxg.caderno

import android.view.MotionEvent
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

internal val LocalPenRouter = staticCompositionLocalOf<PenRouter?> { null }

internal class PenTarget {
    var bounds = Rect.Zero
    var origin = Offset.Zero
    var accepts: () -> Boolean = { false }
    var receive: (MotionEvent) -> Unit = {}
}

internal class PenRouter {
    private val targets = linkedSetOf<PenTarget>()
    private var active: PenTarget? = null
    private var pointerId = -1
    private var exclusive = false

    fun add(target: PenTarget) { targets.add(target) }

    fun remove(target: PenTarget) {
        targets.remove(target)
        if (active === target) active = null
    }

    fun dispatch(event: MotionEvent, cancelPager: (MotionEvent) -> Unit): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        if (action == MotionEvent.ACTION_DOWN) {
            active = null
            pointerId = -1
            exclusive = false
        }
        if (!exclusive && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) && event.isPen(index)) {
            val point = Offset(event.getX(index), event.getY(index))
            val penTarget = targets.lastOrNull { it.accepts() && it.bounds.contains(point) } ?: return false
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                val cancel = MotionEvent.obtain(event)
                try {
                    cancel.action = MotionEvent.ACTION_CANCEL
                    cancelPager(cancel)
                } finally { cancel.recycle() }
            }
            active = penTarget
            pointerId = event.getPointerId(index)
            exclusive = true
        }
        if (!exclusive) return false
        val current = event.findPointerIndex(pointerId)
        val target = active
        if (target != null && current >= 0) {
            val local = MotionEvent.obtain(event)
            try {
                local.offsetLocation(-target.origin.x, -target.origin.y)
                target.receive(local)
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
                    (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(index) == pointerId)) {
                    active = null
                }
            } finally { local.recycle() }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            active = null
            exclusive = false
            pointerId = -1
        }
        return true
    }
}
