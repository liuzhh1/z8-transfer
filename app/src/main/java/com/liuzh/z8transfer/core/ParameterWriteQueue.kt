package com.liuzh.z8transfer.core

/** Latest numeric value per setting, with at most one write awaiting camera readback.
 * The owner serializes offer/poll/completion with its session submission and lifecycle changes.
 * Other remote actions are deliberately never retained or replayed.
 */
class ParameterWriteQueue {
    private val waiting = linkedMapOf<ShootingSetting, RemoteAction.SetParameter>()
    private var inFlight: RemoteAction.SetParameter? = null

    val pending: Boolean get() = inFlight != null || waiting.isNotEmpty()

    fun offer(action: RemoteAction): Boolean {
        if (action !is RemoteAction.SetParameter) return false
        waiting[action.setting] = action
        return true
    }

    fun poll(): RemoteAction.SetParameter? {
        if (inFlight != null) return null
        val entry = waiting.entries.firstOrNull() ?: return null
        waiting.remove(entry.key)
        return entry.value.also { inFlight = it }
    }

    /** A failed operation stops the entire burst; only a new offer can start another write. */
    fun complete(success: Boolean) {
        inFlight = null
        if (!success) waiting.clear()
    }

    /** End this lifecycle, including an outstanding write. Old completions must be ignored by the owner. */
    fun clear() {
        inFlight = null
        waiting.clear()
    }
}
