package com.example.scrollfit.core.usage

import com.example.scrollfit.core.budget.SessionAccess
import java.time.Instant

/** UI-thread adapter: immediate safe-surface dismissal and stale worker-result invalidation. */
class MonitorPresentation(
    private val show: (String, BlockReason, SessionAccess?) -> Boolean,
    private val hide: () -> Boolean,
    private val showFocus: (String, Instant) -> Boolean = { app, _ -> show(app, BlockReason.SCHEDULED_FOCUS, null) },
) {
    private var revision = 0L
    private var target: String? = null
    fun transition(foreground: String?, pause: Boolean): Long {
        revision++
        if (pause || foreground != target) if (hide()) target = null
        return revision
    }
    fun pause(): Boolean {
        revision++
        val removed = hide()
        if (removed) target = null
        return removed
    }
    fun present(ticket: Long, decision: MonitorDecision): Boolean {
        if (ticket != revision) return false
        val app = decision.foreground
        val reason = decision.blockedBy
        if (app != null && reason != null) {
            val shown = if (reason == BlockReason.SCHEDULED_FOCUS && decision.focusEnd != null)
                showFocus(app, decision.focusEnd) else show(app, reason, decision.sessionAccess)
            if (!shown) return false
            target = app
        } else {
            if (!hide()) return false
            target = null
        }
        return true
    }
}
